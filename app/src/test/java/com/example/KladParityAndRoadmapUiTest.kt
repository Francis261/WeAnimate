package com.example

import com.example.ai.artist.StudioBridgeRequest
import com.example.ai.artist.StudioToolBridge
import com.example.data.model.CanvasAnnotation
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.RigidAttachment
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.engine.AnimationQcEngine
import com.example.engine.CanvasRenderer
import com.example.engine.MotionAnalysisEngine
import com.example.engine.RigWeightBrushEngine
import com.example.engine.SkeletonEngine
import com.example.engine.SvgAndGameExportEngine
import com.example.engine.WeightBrushMode
import org.json.JSONArray
import org.json.JSONObject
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
class KladParityAndRoadmapUiTest {

    private fun sampleProject(elements: List<StrokeElement> = emptyList()): ProjectData {
        return ProjectData(
            title = "Knight Walk",
            aspectRatio = 4f / 3f,
            fps = 12,
            frameCount = 12,
            layers = listOf(
                LayerData(
                    name = "Hero <Body> & Armor",
                    frames = List(12) { idx ->
                        FrameData(elements = if (idx == 0) elements else emptyList())
                    }
                )
            ),
        )
    }

    @Test
    fun weightBrush_addRemoveSmoothStayNormalizedAndFinite() {
        val rig = RigWeightBrushEngine.createArmRig()
        val stroke = StrokeElement(
            points = listOf(
                NormalizedPoint(0.42f, 0.45f),
                NormalizedPoint(0.52f, 0.47f),
                NormalizedPoint(0.62f, 0.45f),
            )
        )
        val initial = SkeletonEngine.computeAutoWeights(stroke, rig)
        val afterAdd = RigWeightBrushEngine.applyWeightBrush(
            element = stroke,
            existingBinding = initial,
            skeleton = rig,
            targetBoneId = "bone_upper_arm",
            centerX = 0.52f,
            centerY = 0.47f,
            radiusNorm = 0.15f,
            strength = 0.6f,
            mode = WeightBrushMode.ADD,
        )
        val afterRemove = RigWeightBrushEngine.applyWeightBrush(
            element = stroke,
            existingBinding = afterAdd,
            skeleton = rig,
            targetBoneId = "bone_upper_arm",
            centerX = 0.52f,
            centerY = 0.47f,
            radiusNorm = 0.15f,
            strength = 0.5f,
            mode = WeightBrushMode.REMOVE,
        )
        val afterSmooth = RigWeightBrushEngine.applyWeightBrush(
            element = stroke,
            existingBinding = afterRemove,
            skeleton = rig,
            targetBoneId = "bone_forearm",
            centerX = 0.52f,
            centerY = 0.47f,
            radiusNorm = 0.25f,
            strength = 0.5f,
            mode = WeightBrushMode.SMOOTH,
        )

        val upperBefore = RigWeightBrushEngine.weightsForBone(initial, "bone_upper_arm", 3)[1]
        val upperAfterAdd = RigWeightBrushEngine.weightsForBone(afterAdd, "bone_upper_arm", 3)[1]
        assertTrue("ADD should increase target bone influence", upperAfterAdd > upperBefore)
        afterSmooth.pointWeights.forEach { weights ->
            assertTrue("All weights must remain valid and normalized", SkeletonEngine.areWeightsValid(weights))
        }
    }

    @Test
    fun humanoidRig_hierarchyValid_andLiveDeformationPreservesRestPoseAndRigidShield() {
        val rig = RigWeightBrushEngine.createHumanoidRig()
        val validation = SkeletonEngine.validateHierarchy(rig)
        assertTrue("Humanoid hierarchy must be valid: ${validation.errors}", validation.isValid)
        assertTrue(rig.bones.size >= 15)

        val shield = StrokeElement(
            id = "shield_el",
            partId = "shield",
            points = listOf(
                NormalizedPoint(0.40f, 0.40f),
                NormalizedPoint(0.48f, 0.40f),
                NormalizedPoint(0.44f, 0.50f),
            ),
        )
        val attached = rig.copy(
            rigidAttachments = listOf(
                RigidAttachment(name = "Shield", boneId = "l_forearm", elementId = shield.id)
            ),
            bones = rig.bones.map { b ->
                if (b.id == "l_upper_arm") b.copy(poseTransform = b.poseTransform.copy(localRotationDeg = -90f))
                else b
            },
        )
        val deformed = CanvasRenderer.resolveDeformedElements(listOf(shield), listOf(attached)).first()
        // Rest pose element must NOT be mutated
        assertEquals(0.40f, shield.points.first().x, 1e-6f)
        // Deformed shield MUST have moved
        val moved = kotlin.math.abs(deformed.points.first().x - shield.points.first().x) > 0.01f ||
            kotlin.math.abs(deformed.points.first().y - shield.points.first().y) > 0.01f
        assertTrue("Rigidly attached shield should follow posed arm bone", moved)
        // Edge lengths must stay invariant (zero stretch/shear)
        val maxDrift = AnimationQcEngine.maxRigidEdgeDrift(shield.points, deformed.points)
        assertTrue("Rigid prop edge drift should be ~0, was $maxDrift", maxDrift < 0.001f)
    }

    @Test
    fun svgAndGodotExport_produceValidEscapedVectorAndSpriteFrames() {
        val stroke = StrokeElement(
            partId = "sword",
            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f)),
            colorArgb = 0xFFFF1F71L,
        )
        val rect = StrokeElement(
            shapeKind = ShapeKind.RECT,
            shapeFilled = true,
            points = listOf(NormalizedPoint(0.1f, 0.1f), NormalizedPoint(0.3f, 0.3f)),
            colorArgb = 0xFF00E5A3L,
        )
        val label = StrokeElement(
            textContent = "Atk & Crit <1>",
            points = listOf(NormalizedPoint(0.5f, 0.5f)),
            colorArgb = 0xFFFFFFFFL,
        )
        val project = sampleProject(listOf(stroke, rect, label)).copy(
            animationClips = listOf(MotionAnalysisEngine.createWalkCycleClip(name = "Walk Fast", frameCount = 12)),
            annotations = listOf(CanvasAnnotation(text = "DO_NOT_EXPORT_ME")),
        )

        val svg = SvgAndGameExportEngine.exportFrameToSvg(project, 0)
        assertTrue(svg.contains("<svg"))
        assertTrue(svg.contains("Hero &lt;Body&gt; &amp; Armor"))
        assertTrue(svg.contains("<path"))
        assertTrue(svg.contains("<rect"))
        assertTrue(svg.contains("Atk &amp; Crit &lt;1&gt;"))
        assertFalse("Annotations must never be exported into SVG", svg.contains("DO_NOT_EXPORT_ME"))

        val tres = SvgAndGameExportEngine.exportGodotSpriteFramesTres(project)
        assertTrue(tres.contains("[gd_resource type=\"SpriteFrames\""))
        assertTrue(tres.contains("AtlasTexture_0"))
        assertTrue(tres.contains("&\"walk_fast\""))

        val atlasJson = JSONObject(SvgAndGameExportEngine.exportAtlasMetadataJson(project))
        assertEquals(12, atlasJson.getJSONArray("frames").length())
        assertEquals(1, atlasJson.getJSONArray("clips").length())
    }

    @Test
    fun studioToolBridge_enforcesAuthRejectsPathsAndExecutesMutations() {
        val project = sampleProject()
        val token = "session_abc123"

        // Unauthorized token rejected
        val unauth = StudioToolBridge.dispatch(
            project = project,
            request = StudioBridgeRequest("studio.inspect", "wrong_token"),
            authorizedToken = token,
        )
        assertFalse(unauth.ok)

        // Arbitrary filesystem path rejected
        val badPath = StudioToolBridge.dispatch(
            project = project,
            request = StudioBridgeRequest("studio.export_svg", token, JSONObject().put("outputPath", "/etc/passwd")),
            authorizedToken = token,
        )
        assertFalse(badPath.ok)

        // Valid stroke mutation preserves undo snapshot
        val pts = JSONArray()
            .put(JSONObject().put("x", 0.2).put("y", 0.3))
            .put(JSONObject().put("x", 0.7).put("y", 0.3))
        val drawRes = StudioToolBridge.dispatch(
            project = project,
            request = StudioBridgeRequest("studio.draw_stroke", token, JSONObject().put("points", pts).put("label", "Line")),
            authorizedToken = token,
        )
        assertTrue("Expected draw_stroke success, got: ${drawRes.message}", drawRes.ok)
        assertNotNull(drawRes.updatedProject)
        assertNotNull(drawRes.undoSnapshot)
        assertEquals(1, drawRes.updatedProject!!.layers.first().frames.first().elements.size)
        assertEquals(0, drawRes.undoSnapshot!!.layers.first().frames.first().elements.size)

        // Out-of-bounds coord rejected
        val badPts = JSONArray()
            .put(JSONObject().put("x", 1.5).put("y", 0.2))
            .put(JSONObject().put("x", 0.5).put("y", 0.5))
        val badCoord = StudioToolBridge.dispatch(
            project = project,
            request = StudioBridgeRequest("studio.draw_stroke", token, JSONObject().put("points", badPts)),
            authorizedToken = token,
        )
        assertFalse(badCoord.ok)
    }

    @Test
    fun animationQcEngine_flagsClippingAndBlocksBrokenRig() {
        val clipped = StrokeElement(
            points = listOf(NormalizedPoint(0.0f, 0.5f), NormalizedPoint(0.6f, 0.5f))
        )
        val okReport = AnimationQcEngine.evaluateProject(sampleProject(listOf(clipped)), focusFrameIndex = 0)
        assertTrue(okReport.findings.any { it.category.name == "FRAMING" })

        val badRig = RigWeightBrushEngine.createArmRig().copy(
            rigidAttachments = listOf(RigidAttachment(name = "Sword", boneId = "missing_bone"))
        )
        val blockedReport = AnimationQcEngine.evaluateProject(
            sampleProject(listOf(clipped)).copy(skeletons = listOf(badRig)),
            focusFrameIndex = 0,
        )
        assertFalse("Missing bone attachment must fail verification gate", blockedReport.passedGate)
        assertTrue(blockedReport.rigErrorCount > 0)
    }
}
