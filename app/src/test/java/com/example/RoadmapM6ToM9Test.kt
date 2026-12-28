package com.example

import com.example.ai.AiProviderConfig
import com.example.ai.AiProviderProtocol
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiStudioInspector
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistInspectionRequest
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.ArtistViewportMode
import com.example.ai.artist.ExternalToolCallingArtistProvider
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.BoneData
import com.example.data.model.CanvasAnnotation
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.RigidAttachment
import com.example.data.model.StrokeElement
import com.example.engine.AnimationQcEngine
import com.example.engine.CanvasRenderer
import com.example.engine.MotionAnalysisEngine
import com.example.engine.RigWeightBrushEngine
import com.example.engine.SkeletonEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoadmapM6ToM9Test {

    private fun walkProject(): ProjectData {
        val frames = List(12) { f ->
            val x = 0.2f + (f / 11f) * 0.5f
            FrameData(
                elements = listOf(
                    StrokeElement(
                        partId = "left_foot",
                        points = listOf(NormalizedPoint(x, 0.78f), NormalizedPoint(x + 0.04f, 0.78f)),
                        colorArgb = 0xFF00E5A3L,
                    )
                )
            )
        }
        return ProjectData(
            title = "Walk Test",
            aspectRatio = 1f,
            fps = 12,
            frameCount = 12,
            layers = listOf(LayerData(name = "Hero", frames = frames)),
            animationClips = listOf(MotionAnalysisEngine.createWalkCycleClip(frameCount = 12)),
        )
    }

    @Test
    fun m6_m7_allVisionInspectionModesRenderValidBitmaps() {
        val project = walkProject()
        for (mode in listOf(
            ArtistViewportMode.SILHOUETTE,
            ArtistViewportMode.MOTION_PATH,
            ArtistViewportMode.CONTACT_SHEET,
            ArtistViewportMode.LOOP_SEAM,
        )) {
            val bmp = AiStudioInspector.renderInspectionBitmap(project, 0, ArtistInspectionRequest(mode))
            assertTrue("$mode width must be > 0", bmp.width > 0)
            assertTrue("$mode height must be > 0", bmp.height > 0)
            bmp.recycle()
        }
    }

    @Test
    fun m8_externalProvider_validatesReadinessAndUsesUnifiedNativeContract() = runTest {
        val cfg = AiProviderConfig(
            id = "openai_test",
            name = "OpenAI Test",
            protocol = AiProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://api.openai.com/v1",
            requiresApiKey = true,
            supportsVision = false,
        )
        assertNotNull(ExternalToolCallingArtistProvider.validateProviderReady(cfg, ""))
        assertNull(ExternalToolCallingArtistProvider.validateProviderReady(cfg, "sk-test"))

        var sawBitmapWhenVisionOff = false
        val fakePlanJson = """{"mainObjective":"Draw shield","summary":"1 stage","stages":[{"title":"Outline","layerRole":"LINE_ART","targetLayerName":"Line Art","goal":"Draw outline"}]}"""
        val fakeStepJson = """{"observation":"Blank canvas","critique":"Drawing now","stageComplete":true,"taskFinished":false,"tools":[{"tool":"DRAW_ELEMENTS","layerName":"Line Art","elements":[{"shape":"PATH","colorHex":"#16161D","points":[{"x":0.3,"y":0.3},{"x":0.7,"y":0.3}]}]}]}"""
        var callCount = 0
        val provider = ExternalToolCallingArtistProvider(
            config = cfg,
            modelId = "gpt-test",
            apiKey = "sk-test",
            transport = { _, _, _, _, _, bmp ->
                if (bmp != null) sawBitmapWhenVisionOff = true
                callCount++
                if (callCount == 1) fakePlanJson else fakeStepJson
            },
        )
        assertTrue(provider.capabilities.supportsToolCalling)
        assertFalse(provider.capabilities.supportsVision)
        assertFalse(provider.capabilities.supportsDirectImageGen)
        assertTrue(provider.tryDirectImageGen("shield", 1f).isFailure)

        val plan = provider.planArtwork("Draw shield", "STUDIO_STATE", null)
        assertEquals("Draw shield", plan.mainObjective)
        assertEquals(1, plan.stages.size)

        val dummyBmp = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
        val step = provider.executeArtistStep("mem", "snap", dummyBmp, "Outline")
        dummyBmp.recycle()
        assertFalse("Bitmap must be omitted when provider vision is disabled", sawBitmapWhenVisionOff)
        assertEquals(1, step.toolCalls.size)
        assertEquals(ArtistNativeToolKind.DRAW_ELEMENTS, step.toolCalls.first().tool)
    }

    @Test
    fun m9_largeProjectSerializationAndDeformationStress() {
        val rig = RigWeightBrushEngine.createHumanoidRig()
        val layers = List(12) { lIdx ->
            LayerData(
                name = "Layer $lIdx",
                frames = List(12) { fIdx ->
                    FrameData(
                        elements = List(9) { eIdx ->
                            StrokeElement(
                                id = "l${lIdx}_f${fIdx}_e$eIdx",
                                partId = if (eIdx == 0) "arm" else null,
                                points = listOf(
                                    NormalizedPoint(0.1f + eIdx * 0.05f, 0.2f),
                                    NormalizedPoint(0.15f + eIdx * 0.05f, 0.3f),
                                    NormalizedPoint(0.2f + eIdx * 0.05f, 0.25f),
                                ),
                            )
                        }
                    )
                }
            )
        }
        val bigProject = ProjectData(
            title = "Stress Studio",
            frameCount = 12,
            layers = layers,
            skeletons = listOf(rig),
            animationClips = listOf(MotionAnalysisEngine.createWalkCycleClip(frameCount = 12)),
            annotations = List(10) { i -> CanvasAnnotation(text = "Note $i", frameIndex = i % 12) },
        )
        // 12 * 12 * 9 = 1,296 strokes
        val startMs = System.currentTimeMillis()
        val json = AnimationJsonSerializer.toJson(bigProject)
        val restored = AnimationJsonSerializer.fromJson(json)
        val deformed = CanvasRenderer.resolveDeformedElements(restored.layers.first().frames.first().elements, restored.skeletons)
        val qc = AnimationQcEngine.evaluateProject(restored, focusFrameIndex = 0)
        val elapsedMs = System.currentTimeMillis() - startMs

        assertEquals(12, restored.layers.size)
        assertEquals(1, restored.skeletons.size)
        assertEquals(10, restored.annotations.size)
        assertEquals(9, deformed.size)
        assertTrue("QC gate should pass for valid stress project", qc.passedGate)
        assertTrue("Stress round-trip should stay fast (<5000ms), took ${elapsedMs}ms", elapsedMs < 5000L)
    }

    @Test
    fun m9_idempotentRetryDoesNotDuplicateStrokes_andCyclicRigIsFlagged() {
        val base = ProjectData(
            title = "Retry Test",
            frameCount = 4,
            layers = listOf(LayerData(name = "Ink", frames = List(4) { FrameData() })),
        )
        val call = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            operationId = "op_unique_retry_1",
            layerName = "Ink",
            frameIndex = 0,
            elements = listOf(
                ArtistElementSpec(
                    shape = "PATH",
                    points = listOf(ArtistPoint(0.2f, 0.2f), ArtistPoint(0.6f, 0.6f)),
                    label = "Sword",
                )
            ),
        )
        val task = ArtistTaskState(originalRequest = "test", mainObjective = "test")
        val first = AiArtistNativeToolExecutor.executeBatch(base, task, 0, 0, listOf(call))
        val second = AiArtistNativeToolExecutor.executeBatch(first.updatedProject, first.updatedTask, 0, 0, listOf(call))
        assertEquals(1, first.updatedProject.layers.first().frames.first().elements.size)
        assertEquals("Retried operationId must NOT duplicate elements", 1, second.updatedProject.layers.first().frames.first().elements.size)

        val cyclicRig = RigWeightBrushEngine.createArmRig().copy(
            bones = listOf(
                BoneData(id = "a", name = "A", parentBoneId = "b"),
                BoneData(id = "b", name = "B", parentBoneId = "a"),
            ),
            rigidAttachments = listOf(RigidAttachment(name = "Ghost", boneId = "missing")),
        )
        assertFalse(SkeletonEngine.validateHierarchy(cyclicRig).isValid)
        val qc = AnimationQcEngine.evaluateProject(base.copy(skeletons = listOf(cyclicRig)))
        assertFalse(qc.passedGate)
        assertTrue(qc.rigErrorCount >= 2)
    }
}
