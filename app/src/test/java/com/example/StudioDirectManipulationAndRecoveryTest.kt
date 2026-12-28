package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.BoneData
import com.example.data.model.BoneInfluence
import com.example.data.model.CanvasAnnotation
import com.example.data.model.ElementSkinBinding
import com.example.data.model.FrameData
import com.example.data.model.IkTarget
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.SkeletonData
import com.example.data.model.StrokeElement
import com.example.data.model.TweenEasing
import com.example.engine.AnimationQcEngine
import com.example.engine.CanvasRenderer
import com.example.engine.PathEditEngine
import com.example.engine.RigWeightBrushEngine
import com.example.engine.SkeletonEngine
import com.example.engine.TweenEngine
import com.example.engine.WeightBrushMode
import com.example.ui.components.findNearestControlPointIndex
import com.example.ui.components.findNearestIkTargetId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioDirectManipulationAndRecoveryTest {

    @Test
    fun hitTest_nearestIkTargetAndControlPoint_respectRadiusAndDisabledTargets() {
        val rig = SkeletonData(
            name = "HitTest Rig",
            bones = listOf(BoneData(id = "b1", name = "Root")),
            ikTargets = listOf(
                IkTarget(id = "ik_disabled", name = "Off", endBoneId = "b1", targetX = 0.2f, targetY = 0.2f, enabled = false),
                IkTarget(id = "ik_hand", name = "Hand", endBoneId = "b1", targetX = 0.6f, targetY = 0.4f, enabled = true),
            ),
        )
        assertNull("Disabled IK target must not be hit", findNearestIkTargetId(rig, 0.2f, 0.2f))
        assertEquals("ik_hand", findNearestIkTargetId(rig, 0.64f, 0.42f))
        assertNull("Far tap must miss IK target", findNearestIkTargetId(rig, 0.1f, 0.9f))

        val stroke = StrokeElement(
            points = listOf(
                NormalizedPoint(0.2f, 0.3f),
                NormalizedPoint(0.5f, 0.5f),
                NormalizedPoint(0.8f, 0.7f),
            ),
        )
        assertEquals(1, findNearestControlPointIndex(stroke, 0.52f, 0.49f))
        assertNull(findNearestControlPointIndex(stroke, 0.05f, 0.95f))
    }

    @Test
    fun nonFiniteCoords_doNotCrashNotesPathEditOrWeightBrush() {
        val proj = ProjectData(
            title = "NaN Guard",
            frameCount = 2,
            layers = listOf(LayerData(name = "Ink", frames = List(2) { FrameData() })),
            annotations = listOf(
                CanvasAnnotation(text = "NaN pin", x = Float.NaN, y = Float.POSITIVE_INFINITY, frameIndex = 0),
            ),
        )
        val bmp = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.BLACK)
        CanvasRenderer.drawAnnotationsOverlay(Canvas(bmp), proj, currentFrameIndex = 0, width = 200f, height = 200f)
        bmp.recycle()

        val el = StrokeElement(points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.6f, 0.6f)))
        val moved = PathEditEngine.movePoint(el, 0, Float.NaN, Float.NEGATIVE_INFINITY)
        assertTrue(moved.points[0].x.isFinite() && moved.points[0].y.isFinite())

        val rig = RigWeightBrushEngine.createArmRig()
        val updated = RigWeightBrushEngine.applyWeightBrush(
            element = el,
            existingBinding = null,
            skeleton = rig,
            targetBoneId = rig.bones.first().id,
            centerX = 0.2f,
            centerY = 0.2f,
            radiusNorm = 0.2f,
            strength = 0.5f,
            mode = WeightBrushMode.ADD,
        )
        updated.pointWeights.forEach { list ->
            list.forEach { inf -> assertTrue(inf.weight.isFinite() && inf.weight >= 0f) }
        }
    }

    @Test
    fun corruptedRigReferences_doNotCrashEvaluationOrQc() {
        val brokenRig = SkeletonData(
            name = "Broken Rig",
            bones = listOf(
                BoneData(id = "orphan", name = "Orphan", parentBoneId = "missing_parent_id"),
            ),
            ikTargets = listOf(
                IkTarget(id = "bad_ik", name = "Bad IK", endBoneId = "nope_bone", targetX = 0.8f, targetY = 0.8f, enabled = true),
            ),
            skinBindings = listOf(
                ElementSkinBinding(
                    elementId = "el_missing",
                    pointWeights = listOf(listOf(BoneInfluence(boneId = "deleted_bone", weight = 1f))),
                ),
            ),
        )
        val project = ProjectData(
            title = "Broken Rig Safety",
            frameCount = 2,
            layers = listOf(LayerData(name = "Body", frames = List(2) { FrameData() })),
            skeletons = listOf(brokenRig),
        )
        val poses = SkeletonEngine.evaluateWorldPoses(brokenRig)
        assertEquals(1, poses.size)
        val (solved, _) = SkeletonEngine.applyIkTargets(brokenRig)
        assertNotNull(solved)
        val qc = AnimationQcEngine.evaluateProject(project, 0)
        assertNotNull(qc)
    }

    @Test
    fun semanticTween_matchesPartIdsRegardlessOfListOrder() {
        val armStart = StrokeElement(
            id = "s_arm",
            characterId = "hero",
            partId = "left_arm",
            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.3f, 0.2f)),
        )
        val headStart = StrokeElement(
            id = "s_head",
            characterId = "hero",
            partId = "head",
            points = listOf(NormalizedPoint(0.5f, 0.1f), NormalizedPoint(0.5f, 0.2f)),
        )
        val armEnd = StrokeElement(
            id = "e_arm",
            characterId = "hero",
            partId = "left_arm",
            points = listOf(NormalizedPoint(0.2f, 0.6f), NormalizedPoint(0.3f, 0.6f)),
        )
        val headEnd = StrokeElement(
            id = "e_head",
            characterId = "hero",
            partId = "head",
            points = listOf(NormalizedPoint(0.5f, 0.1f), NormalizedPoint(0.5f, 0.2f)),
        )
        // Reversed order on end frame
        val result = TweenEngine.generateInBetweensDetailed(
            startFrame = FrameData(elements = listOf(armStart, headStart)),
            endFrame = FrameData(elements = listOf(headEnd, armEnd)),
            inBetweenCount = 1,
            easing = TweenEasing.LINEAR,
        )
        val midArm = result.frames.first().elements.first { it.partId == "left_arm" }
        assertEquals("Mid-frame arm Y should interpolate to 0.40", 0.4f, midArm.points.first().y, 0.03f)
    }

    @Test
    fun minimalLegacyJson_roundTripsWithoutRoadmapFields() {
        val legacyJson = """{"id":"legacy_1","title":"Old Sketch","frameCount":2,"fps":12,"layers":[{"id":"l1","name":"Layer 1","frames":[{"elements":[]},{"elements":[]}]}]}"""
        val restored = AnimationJsonSerializer.fromJson(legacyJson)
        assertEquals("Old Sketch", restored.title)
        assertTrue(restored.skeletons.isEmpty())
        assertTrue(restored.annotations.isEmpty())
        assertTrue(restored.animationClips.isEmpty())
    }
}
