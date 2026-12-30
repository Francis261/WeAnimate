package com.example

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.RadialGradient
import com.example.ai.artist.AiToolEditorContext
import com.example.ai.artist.AiArtistContextManager
import com.example.ai.artist.AiArtistDefectDetector
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistSceneBuilder
import com.example.ai.artist.AiArtistWorkingMemory
import com.example.ai.artist.AiContextSection
import com.example.ai.artist.AiPlaybackExportValidator
import com.example.ai.artist.AiStudioInspector
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistInspectionRequest
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.ArtistViewportMode
import com.example.ai.artist.director.AiAnimationDirector
import com.example.ai.artist.director.AnimationPosePhase
import com.example.ai.artist.director.DirectorPoseSpec
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.BoneData
import com.example.data.model.BoneTransform
import com.example.data.model.CameraKeyframe
import com.example.data.model.CharacterIdentity
import com.example.data.model.CharacterPartSpec
import com.example.data.model.FrameData
import com.example.data.model.GradientStop
import com.example.data.model.GradientStyle
import com.example.data.model.JointConstraint
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.ShapeKind
import com.example.data.model.SkeletonData
import com.example.data.model.StrokeElement
import com.example.data.model.StudioRoadmapJsonSerializer
import com.example.engine.CanvasRenderer
import com.example.engine.GifEncoder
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
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AllLimitationsResolvedTest {

    @Test
    fun floodFillBucketSingleSeed_usesFloodFillEngineRasterPatch() {
        val tempDir = Files.createTempDirectory("weanimate_fill_test").toFile()
        try {
            val box = StrokeElement(
                points = listOf(NormalizedPoint(0.25f, 0.25f), NormalizedPoint(0.75f, 0.75f)),
                colorArgb = 0xFF000000L,
                strokeWidthNorm = 0.02f,
                shapeKind = ShapeKind.RECT,
                shapeFilled = false,
            )
            val project = ProjectData(
                title = "FillTest",
                frameCount = 1,
                backgroundColorArgb = 0xFFFFFFFFL,
                layers = listOf(LayerData(name = "Ink", frames = listOf(FrameData(elements = listOf(box))))),
            )
            val outcome = AiArtistNativeToolExecutor.executeBatch(
                initialProject = project,
                initialTask = ArtistTaskState(originalRequest = "fill", mainObjective = "fill"),
                frameIndex = 0,
                initialActiveLayerIndex = 0,
                calls = listOf(
                    ArtistNativeToolCall(
                        tool = ArtistNativeToolKind.FLOOD_FILL,
                        layerName = "Ink",
                        fillMode = "BUCKET",
                        colorHex = "#FF0055",
                        points = listOf(ArtistPoint(0.5f, 0.5f)),
                        insertAtBottom = true,
                    ),
                ),
                editorContext = AiToolEditorContext(rasterCutoutDir = tempDir),
            )
            val filled = outcome.updatedProject.layers[0].frames[0].elements.firstOrNull { it.fillBitmapPath != null }
            assertNotNull("Single-seed BUCKET fill should produce a raster fillBitmapPath via FloodFillEngine", filled)
            assertTrue("Fill PNG patch must exist on disk", File(filled!!.fillBitmapPath!!).exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun studioInspector_respectsApplyCameraFlag() {
        val dot = StrokeElement(
            points = listOf(NormalizedPoint(0.08f, 0.08f), NormalizedPoint(0.22f, 0.22f)),
            colorArgb = 0xFFFF0055L,
            fillColorArgb = 0xFFFF0055L,
            shapeKind = ShapeKind.OVAL,
            shapeFilled = true,
        )
        val project = ProjectData(
            title = "CamTest",
            frameCount = 2,
            backgroundColorArgb = 0xFFFFFFFFL,
            layers = listOf(LayerData(name = "Hero", frames = listOf(FrameData(elements = listOf(dot)), FrameData(elements = listOf(dot))))),
            cameraKeyframes = listOf(
                CameraKeyframe(frameIndex = 0, zoom = 2.2f, centerX = 0.2f, centerY = 0.2f),
            ),
        )
        val withCam = AiStudioInspector.renderInspectionBitmap(
            project, 0, ArtistInspectionRequest(mode = ArtistViewportMode.FULL_CANVAS, applyCamera = true),
        )
        val withoutCam = AiStudioInspector.renderInspectionBitmap(
            project, 0, ArtistInspectionRequest(mode = ArtistViewportMode.FULL_CANVAS, applyCamera = false),
        )
        try {
            val diff = AiStudioInspector.computeChangeRatio(withCam, withoutCam, grid = 24)
            assertTrue("Expected camera transform to change rendered pixels (diff=$diff)", diff > 0.005f)
        } finally {
            withCam.recycle()
            withoutCam.recycle()
        }
    }

    @Test
    fun directorPoseSpec_drivesSkeletonBoneTransformsAndProjectKeyframe() {
        val skeleton = SkeletonData(
            name = "HeroRig",
            characterId = "hero",
            bones = listOf(
                BoneData(id = "hips", name = "Hips", restTransform = BoneTransform(localY = 0.5f)),
                BoneData(
                    id = "spine",
                    name = "Spine",
                    parentBoneId = "hips",
                    constraint = JointConstraint(minRotationDeg = -45f, maxRotationDeg = 45f),
                ),
                BoneData(id = "l_arm", name = "Arm_Left", parentBoneId = "spine"),
                BoneData(id = "r_arm", name = "Arm_Right", parentBoneId = "spine"),
                BoneData(id = "cape", name = "Cape_Tail", parentBoneId = "spine"),
                BoneData(id = "l_foot", name = "Foot_Left", parentBoneId = "hips"),
            ),
        )
        val pose = DirectorPoseSpec(
            frameIndex = 2,
            phase = AnimationPosePhase.PASSING,
            description = "Forward stride",
            hipOffsetY = -0.06f,
            torsoLeanDeg = 18f,
            armSwingNorm = 0.5f,
            secondaryLagNorm = -0.4f,
            footPlanted = true,
            isKeyframe = true,
        )
        val tr = AiAnimationDirector.applyDirectorPoseToSkeleton(skeleton, pose)
        assertEquals(0.44f, tr.getValue("hips").localY, 0.0001f)
        assertEquals(18f, tr.getValue("spine").localRotationDeg, 0.0001f)
        assertEquals(27.5f, tr.getValue("l_arm").localRotationDeg, 0.001f)
        assertEquals(-27.5f, tr.getValue("r_arm").localRotationDeg, 0.001f)
        assertEquals(-14f, tr.getValue("cape").localRotationDeg, 0.001f)
        assertEquals(-4.5f, tr.getValue("l_foot").localRotationDeg, 0.001f)

        val proj = ProjectData(title = "RigTest", frameCount = 4, skeletons = listOf(skeleton))
        val updated = AiAnimationDirector.applyDirectorPoseToProject(proj, pose, characterId = "hero")
        assertEquals(1, updated.skeletons[0].poseKeyframes.size)
        assertEquals(2, updated.skeletons[0].poseKeyframes[0].frameIndex)
    }

    @Test
    fun characterIdentity_sceneScopedPartSpecs_serializeAndFilterDefects() {
        val hero = CharacterIdentity(
            characterId = "hero_1",
            name = "Kuro",
            sceneId = "scene_dojo",
            partSpecs = listOf(
                CharacterPartSpec("head", "Head", "BODY", null, required = true),
                CharacterPartSpec("torso", "Torso", "BODY", null, required = true),
                CharacterPartSpec("sword", "Katana", "PROP", "hand_right", required = true, sceneIds = listOf("scene_battle")),
                CharacterPartSpec("scarf", "Scarf", "OUTFIT", "neck", required = true, sceneIds = listOf("scene_dojo")),
            ),
        )
        val json = StudioRoadmapJsonSerializer.charactersToJson(listOf(hero))
        val decoded = StudioRoadmapJsonSerializer.charactersFromJson(json)
        assertEquals(1, decoded.size)
        assertEquals("scene_dojo", decoded[0].sceneId)
        assertEquals(4, decoded[0].partSpecs.size)
        assertEquals(
            setOf("head", "torso", "scarf"),
            decoded[0].resolvedPartsForScene("scene_dojo").map { it.partId }.toSet(),
        )

        val proj = ProjectData(
            title = "SceneParts",
            frameCount = 1,
            layers = listOf(
                LayerData(
                    name = "Char",
                    frames = listOf(
                        FrameData(
                            elements = listOf(
                                StrokeElement(characterId = "hero_1", partId = "head", points = listOf(NormalizedPoint(0.5f, 0.2f))),
                                StrokeElement(characterId = "hero_1", partId = "torso", points = listOf(NormalizedPoint(0.5f, 0.5f))),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val dojoIssues = AiArtistDefectDetector.detectMissingCharacterParts(proj, 0, decoded, sceneId = "scene_dojo")
        assertTrue("Missing scarf in dojo scene must be flagged", dojoIssues.any { it.component.contains("scarf") })
        assertFalse("Battle-only sword must NOT be flagged in dojo scene", dojoIssues.any { it.component.contains("sword") })

        val otherSceneIssues = AiArtistDefectDetector.detectMissingCharacterParts(proj, 0, decoded, sceneId = "scene_roof")
        assertTrue("Character scoped to scene_dojo must be ignored in scene_roof", otherSceneIssues.isEmpty())
    }

    @Test
    fun multiStopGradient_serializesAndBuildsLinearAndRadialShaders() {
        val stops = listOf(
            GradientStop(0f, 0xFFFF0055L),
            GradientStop(0.5f, 0xFFFFD166L),
            GradientStop(1f, 0xFF00A6FFL),
        )
        val el = StrokeElement(
            points = listOf(NormalizedPoint(0f, 0f), NormalizedPoint(1f, 1f)),
            shapeKind = ShapeKind.RECT,
            shapeFilled = true,
            fillColorArgb = 0xFFFF0055L,
            gradientStyle = GradientStyle.LINEAR,
            gradientStops = stops,
        )
        val project = ProjectData(
            title = "GradTest",
            frameCount = 1,
            layers = listOf(LayerData(name = "Sky", frames = listOf(FrameData(elements = listOf(el))))),
        )
        val restored = AnimationJsonSerializer.fromJson(AnimationJsonSerializer.toJson(project))
        val restoredStops = restored.layers[0].frames[0].elements[0].gradientStops
        assertEquals(3, restoredStops.size)
        assertEquals(0.5f, restoredStops[1].offset, 0.001f)
        assertEquals(0xFFFFD166L, restoredStops[1].colorArgb)

        val lin = CanvasRenderer.buildGradientShader(GradientStyle.LINEAR, 0f, 0f, 100f, 100f, 0xFFFF0055L, 0xFF00A6FFL, stops)
        val rad = CanvasRenderer.buildGradientShader(GradientStyle.RADIAL, 0f, 0f, 100f, 100f, 0xFFFF0055L, 0xFF00A6FFL, stops)
        assertTrue(lin is LinearGradient)
        assertTrue(rad is RadialGradient)
    }

    @Test
    fun gifEncoder_samplesFullTimelineWithAdaptivePalette() {
        val outFile = Files.createTempFile("weanimate_gif_test", ".gif").toFile()
        val colors = listOf(
            Color.rgb(255, 20, 80),
            Color.rgb(20, 180, 255),
            Color.rgb(255, 220, 20),
            Color.rgb(30, 220, 130),
            Color.rgb(180, 40, 255),
            Color.rgb(255, 110, 10),
        )
        try {
            GifEncoder.encode(
                outputFile = outFile,
                width = 32,
                height = 32,
                fps = 12,
                loopForever = true,
                frameCount = colors.size,
                frameProvider = { idx ->
                    Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).also { it.eraseColor(colors[idx]) }
                },
            )
            assertTrue("GIF output file must be non-empty", outFile.length() > 100)
            val header = outFile.readBytes().take(6).toByteArray().toString(Charsets.US_ASCII)
            assertEquals("GIF89a", header)
        } finally {
            outFile.delete()
        }
    }

    @Test
    fun opSignature_isFullSha256AndDetectsChangesBeyondOldTruncationLimits() {
        val baseEls = (1..14).map { i ->
            ArtistElementSpec(
                shape = "PATH",
                colorHex = "#112233",
                label = "s$i",
                points = listOf(ArtistPoint(0.1f, 0.1f), ArtistPoint(0.2f, 0.2f), ArtistPoint(0.3f, 0.3f), ArtistPoint(0.4f, 0.4f), ArtistPoint(0.5f, 0.5f)),
            )
        }
        val modifiedEls = baseEls.toMutableList().apply {
            this[13] = this[13].copy(
                points = this[13].points.toMutableList().apply { this[4] = ArtistPoint(0.9f, 0.9f) },
            )
        }
        val sigA = AiArtistWorkingMemory.computeOpSignature("stage1", ArtistNativeToolCall(tool = ArtistNativeToolKind.DRAW_ELEMENTS, elements = baseEls))
        val sigB = AiArtistWorkingMemory.computeOpSignature("stage1", ArtistNativeToolCall(tool = ArtistNativeToolKind.DRAW_ELEMENTS, elements = modifiedEls))
        assertEquals("SHA-256 hex digest must be 64 characters", 64, sigA.length)
        assertNotEquals("14th element / 5th point change must produce a distinct signature", sigA, sigB)
    }

    @Test
    fun contextManager_recordsOnlyActuallyCompactedSections() {
        val sections = listOf(
            AiContextSection("SINGLE", "short header line", protected = true, priority = 0),
            AiContextSection("MULTI", (1..20).joinToString("\n") { "line $it detail text" }, protected = true, priority = 1),
        )
        val assembly = AiArtistContextManager.assemble(sections, charBudget = 120)
        assertTrue(assembly.wasCompacted)
        assertTrue("MULTI should be recorded as compacted", "MULTI" in assembly.compactedSections)
        assertFalse("Unchanged SINGLE line must not be falsely recorded as compacted", "SINGLE" in assembly.compactedSections)
    }

    @Test
    fun playbackExportValidator_catchesIssuesAndRepairsBackgroundDrift() {
        val bgEl = StrokeElement(
            points = listOf(NormalizedPoint(0f, 0f), NormalizedPoint(1f, 1f)),
            shapeKind = ShapeKind.RECT,
            shapeFilled = true,
            fillColorArgb = 0xFF203040L,
        )
        val bgLayer = LayerData(
            name = "Background",
            frames = listOf(FrameData(elements = listOf(bgEl)), FrameData(elements = emptyList()), FrameData(elements = listOf(bgEl))),
        )
        val ballLayer = LayerData(
            name = "Ball",
            frames = listOf(
                FrameData(elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.2f, 0.2f))))),
                FrameData(elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.5f, 0.5f))))),
                FrameData(elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.8f, 0.2f)), fillBitmapPath = "/nonexistent/missing.png"))),
            ),
        )
        val proj = ProjectData(title = "ValTest", frameCount = 3, fps = 12, layers = listOf(bgLayer, ballLayer))
        var scene = AiArtistSceneBuilder.sync(com.example.ai.artist.AiArtistSceneModel(), proj)
        scene = AiArtistSceneBuilder.acceptBackground(scene, proj, 0)

        val beforeReport = AiPlaybackExportValidator.validateProject(proj, scene, checkAssetFilesOnDisk = true)
        assertFalse(beforeReport.passed)
        assertTrue(beforeReport.issues.any { it.code == "BACKGROUND_DRIFT" })
        assertTrue(beforeReport.issues.any { it.code == "MISSING_ASSET" })

        val (repairedProj, afterReport) = AiPlaybackExportValidator.validateAndRepair(proj, scene, checkAssetFilesOnDisk = false)
        assertEquals(0, afterReport.metrics.driftedBackgroundFrames)
        assertTrue("Repaired background frame 1 should now contain bg element", repairedProj.layers[0].frames[1].elements.isNotEmpty())
        assertTrue(afterReport.passed)
    }
}
