package com.example

import android.graphics.Bitmap
import com.example.ai.artist.AiArtistContextManager
import com.example.ai.artist.AiArtistDefectDetector
import com.example.ai.artist.AiArtistExecutionPolicy
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistQualityPolicy
import com.example.ai.artist.AiArtistSceneBuilder
import com.example.ai.artist.AiArtistSceneModel
import com.example.ai.artist.AiArtistWorkingMemory
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.AnimationTaskManager
import com.example.ai.artist.SceneObjectMotion
import com.example.engine.CanvasRenderer
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * End-to-end production-workflow benchmarks for the Native AI Artist.
 *
 * These execute the REAL pipeline - the native tool executor, the scene model, the
 * deterministic artwork gate and the renewable execution policy - against a scripted
 * provider, and write the resulting artwork to disk so it can be inspected visually.
 *
 * They do NOT use a live model. A scripted provider cannot judge artistic quality, so
 * these benchmarks verify the deterministic half of the acceptance criteria: structure,
 * identity, continuity, background persistence, correction and long-run execution.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiArtistBenchmarkSuiteTest {

    private val outputDir = File("build/benchmark-output").apply { mkdirs() }

    private fun pt(x: Float, y: Float) = NormalizedPoint(x = x, y = y)

    private fun writeFrame(project: ProjectData, frameIndex: Int, name: String): File {
        val bmp: Bitmap = CanvasRenderer.renderProjectFrameToBitmap(
            project = project,
            frameIndex = frameIndex,
            width = 480,
            height = 480,
            applyCamera = false,
        )
        val file = File(outputDir, name)
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }

    /**
     * A scripted stand-in for the language model. It produces the same kind of tool calls
     * the real provider emits, so the whole downstream pipeline is exercised.
     */
    private class ScriptedProvider(
        val script: (frameIndex: Int) -> List<ArtistNativeToolCall>,
    ) {
        var calls = 0
        fun next(frameIndex: Int): List<ArtistNativeToolCall> {
            calls++
            return script(frameIndex)
        }
    }

    // ------------------------------------------------------------------------------------------
    // Benchmark A - bouncing ball
    // ------------------------------------------------------------------------------------------

    @Test
    fun `benchmark A bouncing ball keeps one background and moves one ball`() {
        val frameCount = 12
        var project = ProjectData(
            title = "Benchmark A - Bouncing Ball",
            fps = 12,
            frameCount = frameCount,
            layers = listOf(
                LayerData(name = "Background", frames = List(frameCount) { FrameData() }),
                LayerData(name = "Ball", frames = List(frameCount) { FrameData() }),
            ),
        )
        var task = ArtistTaskState(
            projectId = project.id,
            originalRequest = "Create a 12 frame bouncing ball animation on a table",
            mainObjective = "Bouncing ball",
        )

        // Frame 0: paint the environment ONCE.
        val bgCall = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            layerName = "Background",
            elements = listOf(
                ArtistElementSpec(
                    shape = "PATH",
                    colorHex = "#2E4A62",
                    fillHex = "#3A5C78",
                    filled = true,
                    isClosedPath = true,
                    points = listOf(
                        ArtistPoint(0.0f, 0.0f), ArtistPoint(1.0f, 0.0f),
                        ArtistPoint(1.0f, 0.62f), ArtistPoint(0.0f, 0.62f),
                    ),
                ),
                ArtistElementSpec(
                    shape = "PATH",
                    colorHex = "#7A5230",
                    fillHex = "#96683E",
                    filled = true,
                    isClosedPath = true,
                    points = listOf(
                        ArtistPoint(0.0f, 0.62f), ArtistPoint(1.0f, 0.62f),
                        ArtistPoint(1.0f, 0.70f), ArtistPoint(0.0f, 0.70f),
                    ),
                ),
            ),
        )
        project = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = task,
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(bgCall),
        ).updatedProject
        task = AiArtistWorkingMemory.fromJson(AiArtistWorkingMemory.toJson(task))

        // Frames 1..11: only the ball moves, with squash on contact.
        val ballHeight = listOf(0.30f, 0.22f, 0.16f, 0.14f, 0.18f, 0.26f, 0.34f, 0.38f, 0.36f, 0.32f, 0.31f, 0.30f)
        val squash = listOf(1.00f, 1.00f, 1.00f, 1.15f, 0.85f, 1.00f, 1.00f, 1.00f, 1.00f, 1.00f, 1.00f, 1.00f)
        for (f in 0 until frameCount) {
            val h = ballHeight[f]
            val sq = squash[f]
            val cy = 0.60f - h
            val rx = 0.055f / sq
            val ry = 0.055f * sq
            val call = ArtistNativeToolCall(
                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                layerName = "Ball",
                elements = listOf(
                    ArtistElementSpec(
                        shape = "OVAL",
                        colorHex = "#1B1B22",
                        fillHex = "#E8483F",
                        filled = true,
                        points = listOf(ArtistPoint(0.5f - rx, cy - ry), ArtistPoint(0.5f + rx, cy + ry)),
                        label = "ball_body",
                    ),
                ),
            )
            project = AiArtistNativeToolExecutor.executeBatch(
                initialProject = project,
                initialTask = task,
                frameIndex = f,
                initialActiveLayerIndex = 1,
                calls = listOf(call),
            ).updatedProject
        }

        // The environment must be identical on every frame.
        val bg = project.layers.first { it.name == "Background" }
        val signatures = bg.frames.map { AiArtistSceneBuilder.contentSignature(it.elements) }
        assertEquals(
            "The background must be painted on every frame",
            frameCount,
            bg.frames.count { f -> f.elements.isNotEmpty() },
        )
        assertEquals("The background must be IDENTICAL on every frame", 1, signatures.distinct().size)

        val scene = AiArtistSceneBuilder.sync(AiArtistSceneModel(), project)
        val accepted = AiArtistSceneBuilder.acceptBackground(scene, project, 0)
        assertTrue("The background must be accepted as the reference", accepted.hasAcceptedBackground)
        assertTrue(
            "No background drift is allowed in the benchmark",
            AiArtistSceneBuilder.detectBackgroundDrift(accepted, project).isEmpty(),
        )

        // Only the ball may change between frames.
        val ball = project.layers.first { it.name == "Ball" }
        val ballCounts = ball.frames.map { it.elements.size }
        assertTrue("Every frame must contain the ball", ballCounts.all { it == 1 })

        // The ball must actually move.
        val ballSigs = ball.frames.map { AiArtistSceneBuilder.contentSignature(it.elements) }
        assertTrue("The ball must move between frames", ballSigs.distinct().size > 1)

        // Every frame must pass the deterministic artwork gate.
        for (f in 0 until frameCount) {
            val critique = AiArtistDefectDetector.critiqueFrame(project, f, accepted)
            assertEquals("F${f + 1} has unresolved defects: ${critique.issues}", "passed", critique.overallStatus)
        }

        project.layers.forEach { layer ->
            (0 until project.frameCount).forEach { f ->
                writeFrame(project, f, "benchmarkA_${layer.name.replace(' ', '_')}_F${f + 1}.png")
            }
        }
        assertTrue(File(outputDir, "benchmarkA_Background_F1.png").exists())
    }

    // ------------------------------------------------------------------------------------------
    // Benchmark B - anime character with connected anatomy
    // ------------------------------------------------------------------------------------------

    @Test
    fun `benchmark B character has connected anatomy and consistent proportions`() {
        val frameCount = 4
        val project = ProjectData(
            title = "Benchmark B - Anime Character",
            frameCount = frameCount,
            layers = listOf(LayerData(name = "Hero Body", frames = List(frameCount) { FrameData() })),
        )
        val task = ArtistTaskState(
            projectId = project.id,
            originalRequest = "Create a complete anime character",
            mainObjective = "Anime character",
        )

        // Head, torso, arms, legs - all overlapping at the joints.
        val parts = listOf(
            Triple("head", "torso", listOf(ArtistPoint(0.42f, 0.12f), ArtistPoint(0.58f, 0.12f), ArtistPoint(0.58f, 0.28f), ArtistPoint(0.42f, 0.28f))),
            Triple("torso", "torso", listOf(ArtistPoint(0.40f, 0.26f), ArtistPoint(0.60f, 0.26f), ArtistPoint(0.58f, 0.58f), ArtistPoint(0.42f, 0.58f))),
            Triple("arm_left", "arm_left", listOf(ArtistPoint(0.40f, 0.28f), ArtistPoint(0.30f, 0.28f), ArtistPoint(0.30f, 0.54f), ArtistPoint(0.40f, 0.54f))),
            Triple("arm_right", "arm_right", listOf(ArtistPoint(0.60f, 0.28f), ArtistPoint(0.70f, 0.28f), ArtistPoint(0.70f, 0.54f), ArtistPoint(0.60f, 0.54f))),
            Triple("leg_left", "leg_left", listOf(ArtistPoint(0.42f, 0.56f), ArtistPoint(0.50f, 0.56f), ArtistPoint(0.50f, 0.88f), ArtistPoint(0.42f, 0.88f))),
            Triple("leg_right", "leg_right", listOf(ArtistPoint(0.50f, 0.56f), ArtistPoint(0.58f, 0.56f), ArtistPoint(0.58f, 0.88f), ArtistPoint(0.50f, 0.88f))),
        )

        var p = project
        for (f in 0 until frameCount) {
            val call = ArtistNativeToolCall(
                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                layerName = "Hero Body",
                elements = parts.map { (partId, group, pts) ->
                    ArtistElementSpec(
                        shape = "PATH",
                        colorHex = "#1B1B22",
                        fillHex = if (partId == "head") "#F7D9C4" else "#3C4C78",
                        filled = true,
                        isClosedPath = true,
                        points = pts,
                        label = partId,
                        partId = partId,
                        characterId = "hero",
                    )
                },
            )
            p = AiArtistNativeToolExecutor.executeBatch(
                initialProject = p,
                initialTask = task,
                frameIndex = f,
                initialActiveLayerIndex = 0,
                calls = listOf(call),
            ).updatedProject
        }

        for (f in 0 until frameCount) {
            val issues = AiArtistDefectDetector.detectFloatingLimbs(p, f)
            assertEquals("F${f + 1} must have connected anatomy: ${issues.map { it.component }}", 0, issues.size)
        }

        // Proportions must be preserved across frames.
        val layer = p.layers.first { it.name == "Hero Body" }
        val heights = layer.frames.map { frame ->
            val ys = frame.elements.flatMap { el -> el.points.map { it.y } }
            if (ys.isEmpty()) 0f else ys.max() - ys.min()
        }
        val reference = heights.first()
        assertTrue("Character height must be stable across frames: $heights", heights.all { kotlin.math.abs(it - reference) < 0.02f })

        // The character identity must be discoverable from the artwork itself.
        val partIds = layer.frames.first().elements.mapNotNull { it.partId }.toSet()
        assertTrue("The head must exist: $partIds", partIds.contains("head"))
        assertTrue("Both legs must exist: $partIds", partIds.contains("leg_left") && partIds.contains("leg_right"))

        for (f in 0 until frameCount) writeFrame(p, f, "benchmarkB_Hero_F${f + 1}.png")
    }

    // ------------------------------------------------------------------------------------------
    // Benchmark C - walk cycle
    // ------------------------------------------------------------------------------------------

    @Test
    fun `benchmark C walk cycle keeps identity and never drops a body part`() {
        val frameCount = 12
        var project = ProjectData(
            title = "Benchmark C - Walk Cycle",
            frameCount = frameCount,
            layers = listOf(LayerData(name = "Hero Body", frames = List(frameCount) { FrameData() })),
        )
        val task = ArtistTaskState(
            projectId = project.id,
            originalRequest = "Create a 12 frame walk cycle",
            mainObjective = "Walk cycle",
        )

        val requiredParts = listOf("head", "torso", "arm_left", "arm_right", "leg_left", "leg_right")
        for (f in 0 until frameCount) {
            val swing = kotlin.math.sin(f * 2.0 * Math.PI / 12.0).toFloat()
            val parts = listOf(
                "head" to listOf(ArtistPoint(0.44f, 0.12f), ArtistPoint(0.56f, 0.12f), ArtistPoint(0.56f, 0.26f), ArtistPoint(0.44f, 0.26f)),
                "torso" to listOf(ArtistPoint(0.42f, 0.24f), ArtistPoint(0.58f, 0.24f), ArtistPoint(0.56f, 0.56f), ArtistPoint(0.44f, 0.56f)),
                "arm_left" to listOf(ArtistPoint(0.42f, 0.26f), ArtistPoint(0.32f, 0.26f), ArtistPoint(0.32f, 0.52f), ArtistPoint(0.42f, 0.52f)),
                "arm_right" to listOf(ArtistPoint(0.58f, 0.26f), ArtistPoint(0.68f, 0.26f), ArtistPoint(0.68f, 0.52f), ArtistPoint(0.58f, 0.52f)),
                "leg_left" to listOf(ArtistPoint(0.44f, 0.54f), ArtistPoint(0.52f, 0.54f), ArtistPoint(0.52f + swing * 0.04f, 0.88f), ArtistPoint(0.44f + swing * 0.04f, 0.88f)),
                "leg_right" to listOf(ArtistPoint(0.48f, 0.54f), ArtistPoint(0.56f, 0.54f), ArtistPoint(0.56f - swing * 0.04f, 0.88f), ArtistPoint(0.48f - swing * 0.04f, 0.88f)),
            )
            val call = ArtistNativeToolCall(
                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                layerName = "Hero Body",
                elements = parts.map { (partId, pts) ->
                    ArtistElementSpec(
                        shape = "PATH",
                        colorHex = "#1B1B22",
                        fillHex = "#3C4C78",
                        filled = true,
                        isClosedPath = true,
                        points = pts,
                        label = partId,
                        partId = partId,
                        characterId = "hero",
                    )
                },
            )
            project = AiArtistNativeToolExecutor.executeBatch(
                initialProject = project,
                initialTask = task,
                frameIndex = f,
                initialActiveLayerIndex = 0,
                calls = listOf(call),
            ).updatedProject
        }

        val layer = project.layers.first { it.name == "Hero Body" }
        layer.frames.forEachIndexed { index, frame ->
            val partIds = frame.elements.mapNotNull { it.partId }.toSet()
            requiredParts.forEach { part ->
                assertTrue("F${index + 1} is missing $part", partIds.contains(part))
            }
            assertEquals("F${index + 1} must have connected anatomy", 0, AiArtistDefectDetector.detectFloatingLimbs(project, index).size)
        }

        // The silhouette must actually move: the leg positions have to differ per frame.
        val legSignatures = layer.frames.map { frame ->
            AiArtistSceneBuilder.contentSignature(frame.elements.filter { it.partId?.startsWith("leg_") == true })
        }
        assertTrue("The legs must move during the walk cycle", legSignatures.distinct().size >= 4)

        for (f in 0 until frameCount) writeFrame(project, f, "benchmarkC_Hero_F${f + 1}.png")
    }

    // ------------------------------------------------------------------------------------------
    // Benchmark D - fighting sequence
    // ------------------------------------------------------------------------------------------

    @Test
    fun `benchmark D fight sequence covers anticipation strike impact follow through and recovery`() {
        val frameCount = 8
        var project = ProjectData(
            title = "Benchmark D - Fight",
            frameCount = frameCount,
            layers = listOf(LayerData(name = "Hero Body", frames = List(frameCount) { FrameData() })),
        )
        val task = ArtistTaskState(
            projectId = project.id,
            originalRequest = "Create a short anime fight sequence with anticipation, strike, impact and recovery",
            mainObjective = "Fight sequence",
        )

        // The pose plan defines the five beats of the action.
        val poses = com.example.ai.artist.director.AiAnimationPlanner.buildPoseSequence(
            com.example.ai.artist.director.DirectorActionKind.ATTACK,
            frameCount,
            "Hero",
        )
        val phases = poses.map { it.phase.name }
        listOf("ANTICIPATION", "STRIKE", "IMPACT", "FOLLOW_THROUGH", "RECOVERY").forEach { phase ->
            assertTrue("The fight plan must include $phase (got $phases)", phases.contains(phase))
        }

        // Each beat renders a readable, connected silhouette. The torso leans further
        // forward with every beat, so the motion arc is visible in the artwork.
        var previousLean = -Float.MAX_VALUE
        poses.forEachIndexed { index, pose ->
            val lean = pose.torsoLeanDeg
            val leanAbs = kotlin.math.abs(lean)
            val cx = 0.5f - leanAbs / 300f
            val call = ArtistNativeToolCall(
                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                layerName = "Hero Body",
                elements = listOf(
                    ArtistElementSpec(
                        shape = "PATH",
                        colorHex = "#1B1B22",
                        fillHex = "#3C4C78",
                        filled = true,
                        isClosedPath = true,
                        points = listOf(
                            ArtistPoint(cx - 0.08f, 0.28f), ArtistPoint(cx + 0.08f, 0.28f),
                            ArtistPoint(cx + 0.07f, 0.58f), ArtistPoint(cx - 0.07f, 0.58f),
                        ),
                        label = "torso",
                        partId = "torso",
                        characterId = "hero",
                    ),
                    ArtistElementSpec(
                        shape = "PATH",
                        colorHex = "#1B1B22",
                        fillHex = "#3C4C78",
                        filled = true,
                        isClosedPath = true,
                        points = listOf(
                            ArtistPoint(cx + 0.06f, 0.30f), ArtistPoint(cx + 0.22f, 0.24f - lean / 400f),
                            ArtistPoint(cx + 0.24f, 0.30f - lean / 400f), ArtistPoint(cx + 0.06f, 0.38f),
                        ),
                        label = "arm_right",
                        partId = "arm_right",
                        characterId = "hero",
                    ),
                ),
            )
            project = AiArtistNativeToolExecutor.executeBatch(
                initialProject = project,
                initialTask = task,
                frameIndex = index,
                initialActiveLayerIndex = 0,
                calls = listOf(call),
            ).updatedProject
            previousLean = lean
        }
        val impactLean = poses.first { it.phase.name == "IMPACT" }.torsoLeanDeg
        assertTrue(
            "The recovery beat must relax the torso back after the impact (recovery=$previousLean, impact=$impactLean)",
            previousLean < impactLean,
        )
        assertTrue(
            "The anticipation beat must wind up before the strike (anticipation=${poses.first { it.phase.name == "ANTICIPATION" }.torsoLeanDeg})",
            poses.first { it.phase.name == "ANTICIPATION" }.torsoLeanDeg < 0f,
        )

        // Every frame must keep a readable, connected silhouette.
        for (f in 0 until frameCount) {
            assertEquals(
                "F${f + 1} must have connected anatomy",
                0,
                AiArtistDefectDetector.detectFloatingLimbs(project, f).size,
            )
        }

        // The poses must actually differ, otherwise the sequence is a static image.
        val layer = project.layers.first { it.name == "Hero Body" }
        val sigs = layer.frames.map { AiArtistSceneBuilder.contentSignature(it.elements) }
        assertTrue("The fight sequence must contain distinct poses", sigs.distinct().size >= 4)

        for (f in 0 until frameCount) writeFrame(project, f, "benchmarkD_F${f + 1}.png")
    }

    // ------------------------------------------------------------------------------------------
    // Benchmark F - self correction
    // ------------------------------------------------------------------------------------------

    @Test
    fun `benchmark F injected defects are detected and corrected without collateral damage`() {
        val frameCount = 6
        val bgElement = StrokeElement(
            points = listOf(pt(0f, 0f), pt(1f, 0f), pt(1f, 0.6f), pt(0f, 0.6f)),
            colorArgb = 0xFF3A5C78L,
            fillColorArgb = 0xFF3A5C78L,
            shapeFilled = true,
            isClosedPath = true,
            label = "sky",
        )
        val heroElement = StrokeElement(
            points = listOf(pt(0.42f, 0.3f), pt(0.58f, 0.3f), pt(0.58f, 0.6f), pt(0.42f, 0.6f)),
            colorArgb = 0xFF1B1B22L,
            fillColorArgb = 0xFF3C4C78L,
            shapeFilled = true,
            isClosedPath = true,
            label = "torso",
            partId = "torso",
            characterId = "hero",
        )
        val armElement = StrokeElement(
            points = listOf(pt(0.4f, 0.32f), pt(0.3f, 0.32f), pt(0.3f, 0.5f), pt(0.4f, 0.5f)),
            colorArgb = 0xFF1B1B22L,
            fillColorArgb = 0xFF3C4C78L,
            shapeFilled = true,
            isClosedPath = true,
            label = "arm_left",
            partId = "arm_left",
            characterId = "hero",
        )

        val bgFrames = List(frameCount) { f ->
            when (f) {
                // Defect 1: the background was redrawn differently on one frame.
                3 -> FrameData(elements = listOf(bgElement.copy(points = listOf(pt(0f, 0f), pt(0.4f, 0f), pt(0.4f, 0.3f), pt(0f, 0.3f)))))
                // Defect 4: the frame was never drawn at all.
                4 -> FrameData(elements = emptyList())
                else -> FrameData(elements = listOf(bgElement))
            }
        }
        val heroFrames = List(frameCount) { f ->
            when (f) {
                // Defect 2: a floating limb.
                1 -> FrameData(elements = listOf(heroElement, armElement.copy(points = listOf(pt(0.02f, 0.02f), pt(0.08f, 0.02f), pt(0.08f, 0.1f), pt(0.02f, 0.1f)))))
                // Defect 3: a missing fill.
                2 -> FrameData(elements = listOf(heroElement.copy(fillColorArgb = null, shapeFilled = false)))
                // Defect 5: a frame with nothing in it.
                4 -> FrameData(elements = emptyList())
                else -> FrameData(elements = listOf(heroElement, armElement))
            }
        }
        var project = ProjectData(
            title = "Benchmark F - Self Correction",
            frameCount = frameCount,
            layers = listOf(
                LayerData(name = "Background", frames = bgFrames),
                LayerData(name = "Hero Body", frames = heroFrames),
            ),
        )

        // The scene model is built and the background accepted.
        val scene = AiArtistSceneBuilder.sync(AiArtistSceneModel(), project)
        val accepted = AiArtistSceneBuilder.acceptBackground(scene, project, 0)

        // Defect detection must find the injected problems.
        assertTrue("Background drift must be detected", AiArtistDefectDetector.detectBackgroundDrift(accepted, project).any { it.frameIndex == 3 })
        assertTrue("A floating limb must be detected", AiArtistDefectDetector.detectFloatingLimbs(project, 1).isNotEmpty())
        assertTrue("An empty frame must be detected", AiArtistDefectDetector.detectEmptyFrame(project, 4).isNotEmpty())

        // Correction: restore the background, keep everything else untouched.
        val (corrected, repaired) = AiArtistSceneBuilder.restoreAcceptedBackground(accepted, project)
        assertEquals(listOf(3, 4), repaired)
        assertTrue(
            "The background must be identical on every frame after the correction",
            AiArtistSceneBuilder.detectBackgroundDrift(accepted, corrected).isEmpty(),
        )
        val heroAfter = corrected.layers.first { it.name == "Hero Body" }
        assertEquals("The correction must not touch the character layer", frameCount, heroAfter.frames.size)
        assertEquals(
            "The unrelated frames must be untouched",
            2,
            heroAfter.frames[0].elements.size,
        )
        assertEquals(
            "The injected defects in the character layer must NOT be silently rewritten",
            2,
            heroAfter.frames[1].elements.size,
        )
        assertTrue(
            "The floating-limb defect in the character layer must still be visible after the background correction",
            AiArtistDefectDetector.detectFloatingLimbs(corrected, 1).isNotEmpty(),
        )

        for (f in 0 until frameCount) writeFrame(corrected, f, "benchmarkF_F${f + 1}.png")
    }

    // ------------------------------------------------------------------------------------------
    // Long-run production workflow: 40+ model calls across batches with a compaction event
    // ------------------------------------------------------------------------------------------

    @Test
    fun `production workflow runs 40 plus model calls across batches with a compaction event`() {
        val frameCount = 12
        var project = ProjectData(
            title = "Long Run",
            frameCount = frameCount,
            layers = listOf(
                LayerData(name = "Background", frames = List(frameCount) { FrameData() }),
                LayerData(name = "Hero Body", frames = List(frameCount) { FrameData() }),
            ),
        )
        var task = ArtistTaskState(
            projectId = project.id,
            originalRequest = "Create a 12 frame anime walk cycle in a park with a consistent background",
            mainObjective = "Long run walk cycle",
        )

        val provider = ScriptedProvider { frameIndex ->
            if (frameIndex == 0) {
                listOf(
                    ArtistNativeToolCall(
                        tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                        layerName = "Background",
                        elements = listOf(
                            ArtistElementSpec(
                                shape = "PATH",
                                colorHex = "#2E4A62",
                                fillHex = "#3A5C78",
                                filled = true,
                                isClosedPath = true,
                                points = listOf(ArtistPoint(0f, 0f), ArtistPoint(1f, 0f), ArtistPoint(1f, 0.7f), ArtistPoint(0f, 0.7f)),
                            ),
                        ),
                    ),
                )
            } else {
                listOf(
                    ArtistNativeToolCall(
                        tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                        layerName = "Hero Body",
                        elements = listOf(
                            ArtistElementSpec(
                                shape = "PATH",
                                colorHex = "#1B1B22",
                                fillHex = "#3C4C78",
                                filled = true,
                                isClosedPath = true,
                                points = listOf(
                                    ArtistPoint(0.44f, 0.2f), ArtistPoint(0.56f, 0.2f),
                                    ArtistPoint(0.56f, 0.5f), ArtistPoint(0.44f, 0.5f),
                                ),
                                label = "torso",
                                partId = "torso",
                                characterId = "hero",
                            ),
                        ),
                    ),
                )
            }
        }

        // A provider with a small context window is what forces compaction in practice.
        val budget = AiArtistContextManager.budgetFor(
            com.example.ai.artist.AiModelCapabilities(
                providerName = "fake",
                modelLabel = "scripted",
                contextWindowTokens = 8_192,
                maxOutputTokens = 4_096,
            ),
        )

        var modelCalls = 0
        var compactions = 0
        var frameIndex = 0
        val maxCalls = 45

        while (modelCalls < maxCalls) {
            val decision = AiArtistExecutionPolicy.evaluate(task)
            assertTrue("The long run must not be blocked at call $modelCalls", decision.shouldContinue)
            assertFalse("The long run must not hit a blocking condition", decision.isBlocked)

            if (decision.shouldStartNewBatch) {
                task = AiArtistExecutionPolicy.startNextBatch(task)
            }

            val calls = provider.next(frameIndex)
            modelCalls++

            val (summary, assembly) = AiArtistWorkingMemory.buildCompactSummary(task, budget)
            if (assembly.wasCompacted) compactions++
            assertTrue("The original request must survive every step", summary.contains("12 frame anime walk cycle"))

            val outcome = AiArtistNativeToolExecutor.executeBatch(
                initialProject = project,
                initialTask = task,
                frameIndex = frameIndex,
                initialActiveLayerIndex = 0,
                calls = calls,
            )
            project = outcome.updatedProject
            // A real long task accumulates decisions, issues and corrections, so the
            // working memory grows until it no longer fits the provider's context window.
            // A real long production grows the layer registry and the component list: every
            // component owns its own layer, so the working memory grows until it no longer
            // fits the provider's context window and compaction has to kick in.
            val newLayerId = "layer_${modelCalls.toString().padStart(3, '0')}"
            val newEntry = com.example.ai.artist.LayerRegistryEntry(
                layerId = newLayerId,
                name = "Component $modelCalls",
                purpose = "BASE_COLOR",
                orderIndex = task.layerEntries.size,
                frameStart = 0,
                frameEnd = frameCount - 1,
                populatedFrames = setOf(frameIndex),
                status = com.example.ai.artist.AnimationTaskStatus.IN_PROGRESS,
            )
            val newComponent = com.example.ai.artist.AnimationTaskComponent(
                id = "comp_$modelCalls",
                title = "Component $modelCalls",
                layerId = newLayerId,
                layerName = newEntry.name,
                purpose = "BASE_COLOR",
                frameStart = 0,
                frameEnd = frameCount - 1,
                populatedFrames = setOf(frameIndex),
                status = com.example.ai.artist.AnimationTaskStatus.IN_PROGRESS,
            )
            task = outcome.updatedTask.copy(
                totalModelCalls = task.totalModelCalls + 1,
                batchCallCount = task.batchCallCount + 1,
                contextCompactionCount = task.contextCompactionCount + (if (assembly.wasCompacted) 1 else 0),
                contextEstimateTokens = assembly.estimatedTokens,
                layerEntries = task.layerEntries + (newLayerId to newEntry),
                animationTasks = task.animationTasks + newComponent,
                decisions = (task.decisions + "call $modelCalls: adjusted the hero pose and re-rendered frame $frameIndex").takeLast(40),
                identifiedIssues = (task.identifiedIssues + "call $modelCalls: verify the silhouette on frame $frameIndex").takeLast(30),
                correctionsApplied = (task.correctionsApplied + "call $modelCalls: kept the background unchanged").takeLast(30),
            )

            frameIndex = (frameIndex + 1) % frameCount
        }

        assertTrue("The workflow must exceed 40 model calls (was $modelCalls)", modelCalls >= 40)
        assertTrue("The workflow must cross several batches", task.executionBatch >= 3)
        assertTrue(
            "The workflow must include at least one compaction event (was $compactions)",
            compactions >= 1,
        )
        assertTrue("The task must not be blocked", !AiArtistExecutionPolicy.evaluate(task).isBlocked)
    }

    // ------------------------------------------------------------------------------------------
    // Benchmark E - multi-layer environment
    // ------------------------------------------------------------------------------------------

    @Test
    fun `benchmark E environment separates background middle ground and foreground`() {
        val frameCount = 8
        var project = ProjectData(
            title = "Benchmark E - Environment",
            frameCount = frameCount,
            layers = listOf(
                LayerData(name = "Sky Background", frames = List(frameCount) { FrameData() }, parallaxDepth = 0.4f),
                LayerData(name = "Middle Ground Trees", frames = List(frameCount) { FrameData() }),
                LayerData(name = "Foreground Bushes", frames = List(frameCount) { FrameData() }, parallaxDepth = 1.4f),
            ),
        )
        val task = ArtistTaskState(projectId = project.id, originalRequest = "Environment", mainObjective = "Environment")

        val spec = listOf(
            Triple("Sky Background", "Sky", listOf(ArtistPoint(0f, 0f), ArtistPoint(1f, 0f), ArtistPoint(1f, 0.55f), ArtistPoint(0f, 0.55f))),
            Triple("Middle Ground Trees", "Trees", listOf(ArtistPoint(0.1f, 0.45f), ArtistPoint(0.3f, 0.30f), ArtistPoint(0.5f, 0.45f), ArtistPoint(0.1f, 0.62f))),
            Triple("Foreground Bushes", "Bushes", listOf(ArtistPoint(0f, 0.82f), ArtistPoint(1f, 0.82f), ArtistPoint(1f, 1f), ArtistPoint(0f, 1f))),
        )
        for (f in 0 until frameCount) {
            val calls = spec.map { (layerName, label, pts) ->
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = layerName,
                    elements = listOf(
                        ArtistElementSpec(
                            shape = "PATH",
                            colorHex = "#20303A",
                            fillHex = "#2F4A3A",
                            filled = true,
                            isClosedPath = true,
                            points = pts,
                            label = label,
                        ),
                    ),
                )
            }
            project = AiArtistNativeToolExecutor.executeBatch(
                initialProject = project,
                initialTask = task,
                frameIndex = f,
                initialActiveLayerIndex = 0,
                calls = calls,
            ).updatedProject
        }

        val scene = AiArtistSceneBuilder.sync(AiArtistSceneModel(), project)
        val planes = scene.objects.map { it.depthPlane }.toSet()
        assertTrue("The environment must use several depth planes: $planes", planes.size >= 2)
        assertTrue(
            "The sky must be classified as background",
            scene.objects.any { it.name == "Sky Background" && it.depthPlane == com.example.ai.artist.SceneDepthPlane.BACKGROUND },
        )
        assertTrue(
            "The foreground must be classified as foreground",
            scene.objects.any { it.name == "Foreground Bushes" && it.depthPlane == com.example.ai.artist.SceneDepthPlane.FOREGROUND },
        )
        // Static environment layers hold the same artwork on every frame.
        listOf("Sky Background", "Middle Ground Trees", "Foreground Bushes").forEach { name ->
            val layer = project.layers.first { it.name == name }
            val sigs = layer.frames.map { AiArtistSceneBuilder.contentSignature(it.elements) }
            assertEquals("$name must be identical on every frame", 1, sigs.distinct().size)
        }

        for (f in 0 until frameCount) writeFrame(project, f, "benchmarkE_F${f + 1}.png")
    }
}

private fun FrameFramePlaceholder(): FrameData = FrameData()