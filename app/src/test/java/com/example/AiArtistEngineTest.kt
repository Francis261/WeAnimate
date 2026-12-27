package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistProvider
import com.example.ai.artist.AiArtistRunMode
import com.example.ai.artist.AiArtistSystemPrompts
import com.example.ai.artist.AiArtistWorkingMemory
import com.example.ai.artist.AiModelCapabilities
import com.example.ai.artist.AiStudioInspector
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistFxSpec
import com.example.ai.artist.ArtistInspectionRequest
import com.example.ai.artist.ArtistLayerRole
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPlanResponse
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistRoutingDecision
import com.example.ai.artist.ArtistStage
import com.example.ai.artist.ArtistStageStatus
import com.example.ai.artist.ArtistStepResponse
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.ArtistViewportMode
import com.example.ai.artist.CapabilityAwareArtistRouter
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.data.model.BrushStyle
import com.example.data.model.DrawingTool
import com.example.data.model.FrameData
import com.example.data.model.GradientStyle
import com.example.data.model.LayerBlendMode
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiArtistEngineTest {

    @Test
    fun workingMemory_roundTripsJsonAndFormatsCompactSummary() {
        val dir = Files.createTempDirectory("ai_artist_mem_test").toFile()
        try {
            val state = ArtistTaskState(
                originalRequest = "Draw a cartoon knight with sword",
                mainObjective = "Create a layered cel-shaded knight holding a glowing sword",
                styleNotes = "Bold ink outlines, warm key light from top-left",
                paletteHexes = listOf("#1B263B", "#C0C7D6", "#D62828", "#FFD166"),
                completionCriteria = listOf("Clear silhouette", "Detailed eyes", "Balanced sword grip"),
                stages = listOf(
                    ArtistStage(title = "Background", layerRole = ArtistLayerRole.BACKGROUND, targetLayerName = "BG", goal = "Sky gradient", status = ArtistStageStatus.COMPLETED, verified = true),
                    ArtistStage(title = "Line Art", layerRole = ArtistLayerRole.LINE_ART, targetLayerName = "Lines", goal = "Clean contours", status = ArtistStageStatus.IN_PROGRESS, attempts = 1),
                    ArtistStage(title = "Shading", layerRole = ArtistLayerRole.SHADING, targetLayerName = "Shade", goal = "Multiply shadows", status = ArtistStageStatus.PENDING),
                ),
                activeStageIndex = 1,
                decisions = listOf("Kept cape sweeping right for dynamism"),
                identifiedIssues = listOf("Left hand slightly small"),
                correctionsApplied = listOf("Widened shoulder armor plates"),
                pendingUserNotes = listOf("Make the sword glow cyan"),
                iterationCount = 2,
                maxIterations = 16,
            )
            AiArtistWorkingMemory.save(dir, state)
            val loaded = AiArtistWorkingMemory.load(dir)
            assertNotNull(loaded)
            assertEquals(state.mainObjective, loaded!!.mainObjective)
            assertEquals(3, loaded.stages.size)
            assertEquals(ArtistStageStatus.COMPLETED, loaded.stages[0].status)
            assertEquals(listOf("Make the sword glow cyan"), loaded.pendingUserNotes)
            assertTrue(loaded.progressPercent in 35..65)

            val summary = AiArtistWorkingMemory.buildCompactSummary(loaded)
            assertTrue(summary.contains("OBJECTIVE:"))
            assertTrue(summary.contains("NEW_USER_STEERING_INSTRUCTIONS"))
            assertTrue(summary.contains("Make the sword glow cyan"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun capabilityRouter_fallsBackToNativeArtistWhenImageGenUnsupportedOrFails() = runBlocking {
        val visionOnlyProvider = object : AiArtistProvider {
            override val capabilities = AiModelCapabilities(
                providerName = "VisionOnlyTest",
                modelLabel = "vision-only-model",
                supportsVision = true,
                supportsToolCalling = true,
                supportsDirectImageGen = false,
            )
            override suspend fun planArtwork(userRequest: String, studioSnapshot: String, currentCanvasBitmap: Bitmap?): ArtistPlanResponse =
                error("not used")
            override suspend fun executeArtistStep(workingMemorySummary: String, studioSnapshot: String, canvasBitmap: Bitmap?, stageInstruction: String): ArtistStepResponse =
                error("not used")
        }

        val d1 = CapabilityAwareArtistRouter.resolveExecutionPath(
            provider = visionOnlyProvider,
            runMode = AiArtistRunMode.DIRECT_IMAGE,
            userRequest = "Draw a sunset",
            projectAspectRatio = 16f / 9f,
        )
        assertTrue(d1 is ArtistRoutingDecision.UseNativeArtist)
        assertNotNull((d1 as ArtistRoutingDecision.UseNativeArtist).fallbackNotice)

        val failingImageGenProvider = object : AiArtistProvider {
            override val capabilities = AiModelCapabilities(
                providerName = "FailingGen",
                modelLabel = "gen-quota-exceeded",
                supportsDirectImageGen = true,
            )
            override suspend fun planArtwork(userRequest: String, studioSnapshot: String, currentCanvasBitmap: Bitmap?): ArtistPlanResponse =
                error("not used")
            override suspend fun executeArtistStep(workingMemorySummary: String, studioSnapshot: String, canvasBitmap: Bitmap?, stageInstruction: String): ArtistStepResponse =
                error("not used")
            override suspend fun tryDirectImageGen(userRequest: String, projectAspectRatio: Float): Result<Bitmap> =
                Result.failure(IllegalStateException("Quota exceeded"))
        }

        val d2 = CapabilityAwareArtistRouter.resolveExecutionPath(
            provider = failingImageGenProvider,
            runMode = AiArtistRunMode.DIRECT_IMAGE,
            userRequest = "Paint a knight",
            projectAspectRatio = 1f,
        )
        assertTrue(d2 is ArtistRoutingDecision.UseNativeArtist)
        assertTrue((d2 as ArtistRoutingDecision.UseNativeArtist).fallbackNotice!!.contains("Quota exceeded"))

        val d3 = CapabilityAwareArtistRouter.resolveExecutionPath(
            provider = failingImageGenProvider,
            runMode = AiArtistRunMode.AUTO,
            userRequest = "Draw a detailed 2D cartoon superhero holding a sword",
            projectAspectRatio = 16f / 9f,
        )
        assertTrue(d3 is ArtistRoutingDecision.UseNativeArtist)
    }

    @Test
    fun nativeToolExecutor_supportsLayersOrganicCurvesGroupingTransformsAndGuardsUserArt() {
        val userEl = StrokeElement(
            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.3f, 0.3f)),
            colorArgb = 0xFF000000,
            label = "user_sketch",
        )
        val userLayer = LayerData(name = "User Art", frames = listOf(FrameData(elements = listOf(userEl))))
        val project = ProjectData(title = "Hero Test", frameCount = 1, layers = listOf(userLayer))
        val task = ArtistTaskState(
            originalRequest = "Draw hero",
            mainObjective = "Hero",
            stages = listOf(ArtistStage(title = "Base", layerRole = ArtistLayerRole.BASE_COLOR, targetLayerName = "Hero Base", goal = "Paint hero")),
        )

        // 1. Create AI layer + draw smooth organic curve + group + transform + recolor
        val exec = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = task,
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.CREATE_LAYER,
                    layerName = "Hero Base",
                    layerRole = "BASE_COLOR",
                    opacity = 0.95f,
                    blendMode = "MULTIPLY",
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "Hero Base",
                    elements = listOf(
                        ArtistElementSpec(
                            shape = "PATH",
                            colorHex = "#D62828",
                            fillHex = "#D62828",
                            gradientEndHex = "#780000",
                            gradientStyle = "LINEAR",
                            brushStyle = "GOUACHE",
                            filled = true,
                            smoothCurve = true,
                            points = listOf(
                                ArtistPoint(0.3f, 0.3f),
                                ArtistPoint(0.5f, 0.2f),
                                ArtistPoint(0.7f, 0.35f),
                                ArtistPoint(0.6f, 0.65f),
                            ),
                            label = "hero_cape",
                            groupTag = "hero",
                        )
                    ),
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.TRANSFORM_ELEMENTS,
                    layerName = "Hero Base",
                    targetLabel = "hero_cape",
                    offsetY = 0.05f,
                    scaleX = 1.1f,
                    scaleY = 1.1f,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.GROUP_ELEMENTS,
                    layerName = "Hero Base",
                    targetLabel = "hero_cape",
                    groupTag = "hero_main",
                ),
            ),
        )
        assertNull(exec.pendingConfirmation)
        assertEquals(2, exec.updatedProject.layers.size)
        val heroLayer = exec.updatedProject.layers[1]
        assertEquals(LayerBlendMode.MULTIPLY, heroLayer.blendMode)
        val cape = heroLayer.frames[0].elements.first()
        // Catmull-Rom smoothing must produce noticeably more points than the 4 control points!
        assertTrue("Expected smoothed curve > 8 pts, got ${cape.points.size}", cape.points.size > 8)
        assertEquals(BrushStyle.GOUACHE, cape.brushStyle)
        assertEquals(GradientStyle.LINEAR, cape.gradientStyle)
        assertEquals("grp_hero_main", cape.groupId)

        // 2. Duplicate op must be deduplicated cleanly
        val dupExec = AiArtistNativeToolExecutor.executeBatch(
            initialProject = exec.updatedProject,
            initialTask = exec.updatedTask,
            frameIndex = 0,
            initialActiveLayerIndex = 1,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "Hero Base",
                    elements = listOf(
                        ArtistElementSpec(
                            shape = "PATH",
                            colorHex = "#D62828",
                            fillHex = "#D62828",
                            gradientEndHex = "#780000",
                            gradientStyle = "LINEAR",
                            brushStyle = "GOUACHE",
                            filled = true,
                            smoothCurve = true,
                            points = listOf(
                                ArtistPoint(0.3f, 0.3f),
                                ArtistPoint(0.5f, 0.2f),
                                ArtistPoint(0.7f, 0.35f),
                                ArtistPoint(0.6f, 0.65f),
                            ),
                            label = "hero_cape",
                            groupTag = "hero",
                        )
                    ),
                )
            ),
        )
        assertEquals(1, dupExec.skippedDuplicates)
        assertEquals(1, dupExec.updatedProject.layers[1].frames[0].elements.size)

        // 3. Clearing a non-AI layer with user artwork MUST pause for confirmation!
        val guardExec = AiArtistNativeToolExecutor.executeBatch(
            initialProject = exec.updatedProject,
            initialTask = exec.updatedTask,
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.CLEAR_LAYER, layerName = "User Art")),
            userConfirmedDestructive = false,
        )
        assertNotNull(guardExec.pendingConfirmation)
        assertEquals(1, guardExec.updatedProject.layers[0].frames[0].elements.size)

        // 4. Once confirmed, destructive op succeeds cleanly.
        val confirmedExec = AiArtistNativeToolExecutor.executeBatch(
            initialProject = exec.updatedProject,
            initialTask = exec.updatedTask,
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.CLEAR_LAYER, layerName = "User Art")),
            userConfirmedDestructive = true,
        )
        assertNull(confirmedExec.pendingConfirmation)
        assertEquals(0, confirmedExec.updatedProject.layers[0].frames[0].elements.size)
    }

    @Test
    fun studioInspector_buildsAccurateSnapshotAndDetectsCanvasChanges() {
        val project = ProjectData(
            title = "Superhero Shot",
            frameCount = 6,
            fps = 12,
            layers = listOf(
                LayerData(
                    name = "Layer 1",
                    frames = List(6) { FrameData() },
                )
            ),
        )
        val snap = AiStudioInspector.buildStudioSnapshot(
            project = project,
            currentFrameIndex = 0,
            activeLayerIndex = 0,
            activeTool = DrawingTool.DRAW,
            brushColorArgb = 0xFFD62828,
            brushSizeNorm = 0.02f,
            selectedElementCount = 2,
            symbols = emptyList(),
        )
        val text = snap.toPromptText()
        assertTrue(text.contains("Superhero Shot"))
        assertTrue(text.contains("#D62828"))
        assertTrue(text.contains("selected=2"))

        val before = AiStudioInspector.renderInspectionBitmap(project, 0, ArtistInspectionRequest(ArtistViewportMode.FULL_CANVAS))
        val drawnProject = project.copy(
            layers = listOf(
                project.layers.first().copy(
                    frames = listOf(
                        FrameData(
                            elements = listOf(
                                StrokeElement(
                                    points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f)),
                                    colorArgb = 0xFFD62828,
                                    strokeWidthNorm = 0.08f,
                                )
                            )
                        )
                    ) + List(5) { FrameData() }
                )
            )
        )
        val after = AiStudioInspector.renderInspectionBitmap(drawnProject, 0, ArtistInspectionRequest(ArtistViewportMode.FULL_CANVAS))
        val ratio = AiStudioInspector.computeChangeRatio(before, after)
        assertTrue("Expected visible pixel change ratio > 0.01, got $ratio", ratio > 0.01f)
        val zoomBmp = AiStudioInspector.renderInspectionBitmap(
            drawnProject,
            0,
            ArtistInspectionRequest(ArtistViewportMode.ZOOM_REGION, left = 0.25f, top = 0.25f, right = 0.75f, bottom = 0.75f),
        )
        assertTrue(zoomBmp.width > 64 && zoomBmp.height > 64)
        before.recycle()
        after.recycle()
        zoomBmp.recycle()

        // Ensure Firebase provider parser handles complex step JSON cleanly
        val stepJson = """
            {
              "observation": "Sky gradient looks smooth, cape needs wider curve.",
              "critique": "Good contrast.",
              "detectedIssues": ["Left hand small"],
              "correctionsNote": "Enlarged left hand",
              "decisionNote": "Rim light cyan from right",
              "stageComplete": false,
              "taskFinished": false,
              "tools": [
                {
                  "tool": "INSPECT_CANVAS",
                  "inspectionMode": "ZOOM_REGION",
                  "regionLeft": 0.3, "regionTop": 0.2, "regionRight": 0.7, "regionBottom": 0.6,
                  "reason": "Inspect facial expression"
                }
              ]
            }
        """.trimIndent()
        val parsed = FirebaseAiArtistProvider.parseStepJson(stepJson, "gemini-4-hydrogen")
        assertFalse(parsed.stageComplete)
        assertEquals(ArtistViewportMode.ZOOM_REGION, parsed.nextInspection?.mode)
    }

    @Test
    fun systemPrompt_coversAllStudioToolsAndBrushes() {
        val prompt = AiArtistSystemPrompts.STEP_SYSTEM_PROMPT
        ArtistNativeToolKind.entries.forEach { kind ->
            assertTrue("System prompt is missing tool ${kind.name}", kind.name in prompt)
        }
        com.example.data.model.BrushStyle.entries.forEach { brush ->
            assertTrue("System prompt is missing brush ${brush.name}", brush.name in prompt)
        }
        com.example.data.model.TextFontFamily.entries.forEach { font ->
            assertTrue("System prompt is missing font ${font.name}", font.name in prompt)
        }
        com.example.data.model.EnhancePreset.entries.forEach { enhance ->
            assertTrue("System prompt is missing enhance preset ${enhance.name}", enhance.name in prompt)
        }
    }

    @Test
    fun extendedStudioTools_executeAndGuardUserArt() {
        val userLayer = LayerData(
            name = "User Base",
            frames = List(6) { idx ->
                if (idx == 0) FrameData(
                    elements = listOf(
                        StrokeElement(
                            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.5f, 0.5f)),
                            colorArgb = 0xFFFF0000L,
                            label = "hero_mark",
                        )
                    )
                ) else FrameData()
            },
        )
        val project = ProjectData(title = "Full Parity", frameCount = 6, fps = 12, layers = listOf(userLayer))
        val task = ArtistTaskState(originalRequest = "Test all tools", mainObjective = "Test all tools")

        // Guard blocks deleting user layer without confirmation
        val deleteGuard = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = task,
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(tool = ArtistNativeToolKind.CREATE_LAYER, layerName = "AI Work"),
                ArtistNativeToolCall(tool = ArtistNativeToolKind.DELETE_LAYER, layerName = "User Base"),
            ),
        )
        assertNotNull(deleteGuard.pendingConfirmation)
        assertTrue(deleteGuard.updatedProject.layers.any { it.name == "User Base" })

        // Run a rich batch across layers, full Text Studio, FX, animation, camera, rig, guides, assets, undo, and export
        val batch = AiArtistNativeToolExecutor.executeBatch(
            initialProject = deleteGuard.updatedProject,
            initialTask = deleteGuard.updatedTask,
            frameIndex = 0,
            initialActiveLayerIndex = 1,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "AI Work",
                    elements = listOf(
                        ArtistElementSpec(
                            shape = "TEXT",
                            text = "BAM!",
                            textSize = 0.14f,
                            textFont = "BANGERS",
                            textStyle = "BOLD",
                            textEffect = "COMIC_POP",
                            textAnimation = "ZOOM_POP",
                            colorHex = "#FFD166",
                            points = listOf(ArtistPoint(0.5f, 0.25f)),
                            label = "sfx_title",
                            groupTag = "title_grp",
                            trackerTagName = "hero_fx",
                        )
                    ),
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DUPLICATE_ELEMENTS,
                    layerName = "AI Work",
                    targetLabel = "sfx_title",
                    offsetX = 0.1f,
                    offsetY = 0.05f,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.ADJUST_COLORS,
                    layerName = "AI Work",
                    targetLabel = "sfx_title",
                    hueShiftDeg = 20f,
                    saturationMult = 1.2f,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.SET_LAYER_FX,
                    layerName = "AI Work",
                    fx = ArtistFxSpec(
                        glowRadius = 10f,
                        glowColorHex = "#00D4FF",
                        enhancePreset = "VIVID",
                        vignette = 0.3f,
                        asKeyframe = true,
                    ),
                    frameIndex = 0,
                    easing = "SMOOTH",
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.ADD_KEYFRAME,
                    layerName = "AI Work",
                    frameIndex = 0,
                    offsetX = 0f,
                    offsetY = 0f,
                    scaleX = 1f,
                    scaleY = 1f,
                    easing = "SMOOTH",
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.ADD_KEYFRAME,
                    layerName = "AI Work",
                    frameIndex = 4,
                    offsetX = 0.2f,
                    offsetY = -0.1f,
                    scaleX = 1.2f,
                    scaleY = 1.2f,
                    easing = "BOUNCE",
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.TWEEN_FRAMES,
                    layerName = "AI Work",
                    frameIndex = 0,
                    endFrameIndex = 4,
                    easing = "EASE_IN_OUT",
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.SET_CAMERA_KEYFRAME,
                    frameIndex = 2,
                    cameraCenterX = 0.6f,
                    cameraCenterY = 0.4f,
                    cameraZoom = 1.5f,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.SET_STUDIO_GUIDES,
                    guideMode = "PERSPECTIVE_1PT",
                    modelSheetPreset = "CARTOON_5",
                    symmetryMode = "HORIZONTAL",
                    onionSkinEnabled = true,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.SAVE_TO_ASSET_LIBRARY,
                    layerName = "AI Work",
                    targetLabel = "sfx_title",
                    assetName = "ComicBam",
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.PLACE_ASSET_SYMBOL,
                    layerName = "AI Work",
                    assetName = "ComicBam",
                    offsetX = -0.1f,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.SET_LAYER_RIG,
                    layerName = "AI Work",
                    rigPivotX = 0.5f,
                    rigPivotY = 0.6f,
                    rigSwingStartDeg = -15f,
                    rigSwingEndDeg = 15f,
                    bakeRigSwing = true,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.SET_STORYBOARD_MARKERS,
                    markerLabels = listOf("Intro", "Impact"),
                    markerFrames = listOf(0, 4),
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.ADD_ACTION_BURST,
                    preset = "RADIAL_SPEED",
                    frameIndex = 2,
                    endFrameIndex = 4,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.ADD_TRANSITION,
                    preset = "IMPACT_SHAKE",
                    frameIndex = 3,
                    endFrameIndex = 5,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.EXPORT_PROJECT,
                    preset = "GIF",
                ),
            ),
        )

        val aiLayer = batch.updatedProject.layers.first { it.name == "AI Work" }
        assertTrue(aiLayer.frames[0].elements.any { it.textFont == com.example.data.model.TextFontFamily.BANGERS && it.textEffect == com.example.data.model.TextEffectKind.COMIC_POP })
        assertTrue(aiLayer.hasFxKeyframes)
        assertTrue(aiLayer.rigConfig.enabled)
        assertEquals(com.example.data.model.FrameTag.INBETWEEN, aiLayer.frames[2].tag)
        assertEquals(com.example.data.model.SymmetryMode.HORIZONTAL, batch.updatedProject.symmetryMode)
        assertEquals(com.example.data.model.GuideMode.PERSPECTIVE_1PT, batch.updatedProject.guideConfig.mode)
        assertEquals(1, batch.newSymbols.size)
        assertEquals("ComicBam", batch.newSymbols.first().name)
        assertEquals("GIF", batch.requestedExportFormat)
        assertEquals(2, batch.updatedProject.sceneMarkers.size)
        assertTrue(batch.updatedProject.cameraKeyframes.isNotEmpty())
        assertTrue(batch.updatedProject.trackerTags.any { it.name == "hero_fx" })
    }
}
