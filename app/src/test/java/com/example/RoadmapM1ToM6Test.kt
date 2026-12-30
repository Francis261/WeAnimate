package com.example

import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiStudioInspector
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.DRAWING_OP_SCHEMA_VERSION
import com.example.ai.artist.DrawingOpStatus
import com.example.ai.artist.DrawingOpValidator
import com.example.ai.artist.DrawingTransaction
import com.example.ai.artist.MAX_ELEMENTS_PER_OP
import com.example.ai.artist.TransactionUndoHelper
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.BoneData
import com.example.data.model.BoneInfluence
import com.example.data.model.BoneTransform
import com.example.data.model.BrushStyle
import com.example.data.model.CanvasAnnotation
import com.example.data.model.DrawingTool
import com.example.data.model.FrameData
import com.example.data.model.GradientStyle
import com.example.data.model.IkTarget
import com.example.data.model.JointConstraint
import com.example.data.model.LayerData
import com.example.data.model.LayerTransform
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.RigidAttachment
import com.example.data.model.SkeletonData
import com.example.data.model.StrokeElement
import com.example.data.model.TweenEasing
import com.example.engine.MatchMethod
import com.example.engine.MotionAnalysisEngine
import com.example.engine.MotionIssueKind
import com.example.engine.PathEditEngine
import com.example.engine.SkeletonEngine
import com.example.engine.TweenEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoadmapM1ToM6Test {

    private fun baseProject(elements: List<StrokeElement> = emptyList(), frameCount: Int = 8): ProjectData =
        ProjectData(
            title = "Roadmap Test",
            fps = 12,
            frameCount = frameCount,
            layers = listOf(
                LayerData(
                    id = "layer_1",
                    name = "Line Art",
                    frames = List(frameCount) { idx ->
                        if (idx == 0) FrameData(id = "f0", elements = elements) else FrameData(id = "f$idx")
                    },
                )
            ),
        )

    // -------------------------------------------------------------------------
    // M1: Contract, validation, idempotency, progressive expansion & undo
    // -------------------------------------------------------------------------

    @Test
    fun m1_validatorRejectsNonFiniteCoordsAndOversizedBatch() {
        val proj = baseProject()
        val badCall = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            elements = listOf(ArtistElementSpec(points = listOf(ArtistPoint(Float.NaN, 0.5f)))),
        )
        val outcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = proj,
            initialTask = ArtistTaskState(originalRequest = "t", mainObjective = "t"),
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(badCall),
        )
        assertEquals(DRAWING_OP_SCHEMA_VERSION, outcome.schemaVersion)
        assertEquals(DrawingOpStatus.VALIDATION_ERROR, outcome.opResults.first().status)
        assertEquals(0, outcome.elementsAddedCount)

        val tooMany = List(MAX_ELEMENTS_PER_OP + 1) {
            ArtistElementSpec(points = listOf(ArtistPoint(0.2f, 0.2f), ArtistPoint(0.4f, 0.4f)))
        }
        val oversized = DrawingOpValidator.validateCall(
            ArtistNativeToolCall(tool = ArtistNativeToolKind.DRAW_ELEMENTS, elements = tooMany),
            proj,
        )
        assertFalse(oversized.isValid)
        assertTrue(oversized.errors.any { it.contains("exceeds max") })
    }

    @Test
    fun m1_progressiveExpansionAndOperationIdDedup() {
        val call = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            operationId = "op_abc",
            layerName = "Line Art",
            elements = listOf(
                ArtistElementSpec(points = listOf(ArtistPoint(0.1f, 0.1f), ArtistPoint(0.3f, 0.3f))),
                ArtistElementSpec(points = listOf(ArtistPoint(0.5f, 0.5f), ArtistPoint(0.7f, 0.7f))),
            ),
        )
        val expanded = AiArtistNativeToolExecutor.expandProgressiveCalls(listOf(call), maxElementsPerBatch = 1)
        assertEquals(2, expanded.size)
        assertEquals("op_abc_0", expanded[0].operationId)
        assertEquals("op_abc_1", expanded[1].operationId)

        val tenElements = call.copy(elements = List(10) { call.elements.first() })
        val grouped = AiArtistNativeToolExecutor.expandProgressiveCalls(listOf(tenElements), maxElementsPerBatch = 8)
        assertEquals("Eight elements should stay together, with only one remainder batch", 2, grouped.size)
        assertEquals(8, grouped[0].elements.size)
        assertEquals(2, grouped[1].elements.size)
        assertEquals("op_abc_0", grouped[0].operationId)
        assertEquals("op_abc_1", grouped[1].operationId)

        val proj = baseProject()
        val first = AiArtistNativeToolExecutor.executeBatch(
            proj, ArtistTaskState(originalRequest = "t", mainObjective = "t"), 0, 0, listOf(call),
        )
        assertEquals(2, first.elementsAddedCount)
        assertEquals(2, first.createdElementIds.size)
        val retry = AiArtistNativeToolExecutor.executeBatch(
            first.updatedProject, first.updatedTask, 0, 0, listOf(call),
        )
        assertEquals(0, retry.elementsAddedCount)
        assertEquals(1, retry.skippedDuplicates)
        assertEquals(DrawingOpStatus.SKIPPED_DUPLICATE, retry.opResults.first().status)
    }

    @Test
    fun m1_selectiveTransactionRollbackPreservesLaterUserEdits() {
        val initialUser = StrokeElement(
            id = "user_0",
            points = listOf(NormalizedPoint(0.1f, 0.1f), NormalizedPoint(0.2f, 0.2f)),
        )
        val before = baseProject(elements = listOf(initialUser))
        val aiOutcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = before,
            initialTask = ArtistTaskState(originalRequest = "sketch", mainObjective = "sketch"),
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "AI Sketch",
                    elements = listOf(ArtistElementSpec(points = listOf(ArtistPoint(0.4f, 0.4f), ArtistPoint(0.6f, 0.6f)))),
                )
            ),
        )
        val tx = DrawingTransaction(
            name = "Sketch",
            beforeSnapshot = before,
            affectedLayerIds = aiOutcome.affectedLayerIds,
            createdLayerIds = aiOutcome.createdLayerIds,
            createdElementIds = aiOutcome.createdElementIds,
            affectedFrameIndices = aiOutcome.affectedFrameIndices,
            opResults = aiOutcome.opResults,
        )
        // Simulate user drawing another stroke on Line Art AFTER the AI transaction
        val laterUser = StrokeElement(
            id = "user_after",
            points = listOf(NormalizedPoint(0.8f, 0.8f), NormalizedPoint(0.9f, 0.9f)),
        )
        val afterUserEdit = aiOutcome.updatedProject.copy(
            layers = aiOutcome.updatedProject.layers.mapIndexed { idx, l ->
                if (idx == 0) l.copy(frames = l.frames.mapIndexed { fi, f -> if (fi == 0) f.copy(elements = f.elements + laterUser) else f })
                else l
            }
        )
        val rolledBack = TransactionUndoHelper.rollbackPreservingLaterEdits(afterUserEdit, tx)
        assertEquals(1, rolledBack.layers.size)
        val remainingIds = rolledBack.layers[0].frames[0].elements.map { it.id }.toSet()
        assertTrue("user_0" in remainingIds)
        assertTrue("user_after" in remainingIds)
        assertTrue(aiOutcome.createdElementIds.none { it in remainingIds })
    }

    // -------------------------------------------------------------------------
    // M2: Path editing & Canvas annotations
    // -------------------------------------------------------------------------

    @Test
    fun m2_pathEditEnginePreservesStylePressureAndMetadata() {
        val el = StrokeElement(
            id = "horn_l",
            points = listOf(
                NormalizedPoint(0.2f, 0.3f, 0.4f),
                NormalizedPoint(0.3f, 0.25f, 0.8f),
                NormalizedPoint(0.4f, 0.2f, 0.5f),
                NormalizedPoint(0.5f, 0.15f, 0.9f),
            ),
            colorArgb = 0xFFFFAA00L,
            brushStyle = BrushStyle.G_PEN,
            opacity = 0.82f,
            fillColorArgb = 0xFF332211L,
            gradientStyle = GradientStyle.LINEAR,
            gradientEndColorArgb = 0xFFFFFFFFL,
            trackerTagId = "tag_horn",
            characterId = "viking",
            partId = "viking.left_horn",
        )
        val inserted = PathEditEngine.insertPoint(el, insertAfterIndex = 1, t = 0.5f)
        assertEquals(5, inserted.points.size)
        assertEquals(0.35f, inserted.points[2].x, 1e-4f)
        assertEquals(0.65f, inserted.points[2].pressure, 1e-4f)
        assertEquals("viking.left_horn", inserted.partId)
        assertEquals("tag_horn", inserted.trackerTagId)
        assertEquals(BrushStyle.G_PEN, inserted.brushStyle)

        val moved = PathEditEngine.movePoint(inserted, pointIndex = 2, newX = 0.36f, newY = 0.24f)
        assertEquals(0.36f, moved.points[2].x, 1e-4f)
        assertEquals(0.65f, moved.points[2].pressure, 1e-4f)

        val deleted = PathEditEngine.deletePoint(moved, pointIndex = 2)
        assertEquals(4, deleted.points.size)

        val smoothed = PathEditEngine.smoothPoints(el, passes = 2, strength = 0.5f)
        assertEquals(el.points.first(), smoothed.points.first())
        assertEquals(el.points.last(), smoothed.points.last())
        assertEquals(0xFF332211L, smoothed.fillColorArgb)

        val tapered = PathEditEngine.applyTaperProfile(el, 0.2f, 1.0f, 0.2f)
        assertTrue(tapered.tapered)
        assertEquals(0.2f, tapered.points.first().pressure, 1e-4f)
        assertEquals(0.2f, tapered.points.last().pressure, 1e-4f)

        val split = PathEditEngine.splitPath(el, splitIndex = 2)
        assertNotNull(split)
        val rejoined = PathEditEngine.joinPaths(split!!.first, split.second)
        assertEquals(el.points.size, rejoined.points.size)
        assertEquals(el.id, rejoined.id)

        val noisy = el.copy(
            points = listOf(
                NormalizedPoint(0.1f, 0.5f),
                NormalizedPoint(0.3f, 0.5005f),
                NormalizedPoint(0.5f, 0.5f),
                NormalizedPoint(0.9f, 0.5f),
            )
        )
        val simplified = PathEditEngine.simplifyPoints(noisy, tolerance = 0.004f)
        assertEquals(2, simplified.points.size)
    }

    @Test
    fun m2_annotationsRoundTripAndInspectorFiltersResolved() {
        val activeNote = CanvasAnnotation(
            id = "n1",
            text = "Keep the axe head behind the right shoulder",
            x = 0.62f,
            y = 0.34f,
            targetLayerId = "layer_1",
            isResolved = false,
        )
        val resolvedNote = CanvasAnnotation(
            id = "n2",
            text = "Old resolved note should not constrain AI",
            x = 0.2f,
            y = 0.2f,
            isResolved = true,
        )
        val proj = baseProject().copy(annotations = listOf(activeNote, resolvedNote))
        val json = AnimationJsonSerializer.toJson(proj)
        val restored = AnimationJsonSerializer.fromJson(json)
        assertEquals(2, restored.annotations.size)
        assertFalse(restored.annotations.first { it.id == "n1" }.isResolved)
        assertTrue(restored.annotations.first { it.id == "n2" }.isResolved)

        val snap = AiStudioInspector.buildStudioSnapshot(
            project = restored,
            currentFrameIndex = 0,
            activeLayerIndex = 0,
            activeTool = DrawingTool.DRAW,
            brushColorArgb = 0xFF111111L,
            brushSizeNorm = 0.01f,
            selectedElementCount = 0,
            symbols = emptyList(),
        )
        val prompt = snap.toPromptText()
        assertTrue(prompt.contains("Keep the axe head behind the right shoulder"))
        assertFalse(prompt.contains("Old resolved note should not constrain AI"))
    }

    @Test
    fun m2_aiToolHandlersEditPathAndManageAnnotations() {
        val beard = StrokeElement(
            id = "beard_el",
            label = "viking_beard",
            points = listOf(
                NormalizedPoint(0.4f, 0.4f),
                NormalizedPoint(0.45f, 0.5f),
                NormalizedPoint(0.55f, 0.5f),
            ),
        )
        val proj = baseProject(elements = listOf(beard))
        val out = AiArtistNativeToolExecutor.executeBatch(
            initialProject = proj,
            initialTask = ArtistTaskState(originalRequest = "refine", mainObjective = "refine"),
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.EDIT_PATH_POINTS,
                    layerName = "Line Art",
                    targetLabel = "viking_beard",
                    pathEditMode = "MOVE",
                    pointIndex = 2,
                    targetX = 0.51f,
                    targetY = 0.49f,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.ADD_ANNOTATION,
                    annotationText = "Check beard jaw width",
                    targetX = 0.5f,
                    targetY = 0.5f,
                ),
            ),
        )
        assertEquals(0.51f, out.updatedProject.layers[0].frames[0].elements[0].points[2].x, 1e-4f)
        assertEquals(1, out.updatedProject.annotations.size)
        val noteId = out.updatedProject.annotations[0].id
        val resolvedOut = AiArtistNativeToolExecutor.executeBatch(
            initialProject = out.updatedProject,
            initialTask = out.updatedTask,
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.RESOLVE_ANNOTATION, annotationId = noteId)),
        )
        assertTrue(resolvedOut.updatedProject.annotations[0].isResolved)
    }

    // -------------------------------------------------------------------------
    // M3: Scenario 4 — Semantic correspondence, resampling, angle wrap & easing
    // -------------------------------------------------------------------------

    @Test
    fun m3_scenario4_semanticCorrespondenceBeatsIndexOrder() {
        val armStart = StrokeElement(
            id = "el_A",
            characterId = "viking",
            partId = "viking.left_forearm",
            points = listOf(NormalizedPoint(0.2f, 0.3f), NormalizedPoint(0.3f, 0.4f)),
        )
        val legStart = StrokeElement(
            id = "el_B",
            characterId = "viking",
            partId = "viking.right_leg",
            points = listOf(NormalizedPoint(0.6f, 0.6f), NormalizedPoint(0.6f, 0.9f)),
        )
        // Reordered, different ID, AND different point count (4 points instead of 2)
        val legEnd = StrokeElement(
            id = "el_Z",
            characterId = "viking",
            partId = "viking.right_leg",
            points = listOf(NormalizedPoint(0.62f, 0.6f), NormalizedPoint(0.62f, 0.9f)),
        )
        val armEnd = StrokeElement(
            id = "el_Q",
            characterId = "viking",
            partId = "viking.left_forearm",
            points = listOf(
                NormalizedPoint(0.25f, 0.3f),
                NormalizedPoint(0.30f, 0.32f),
                NormalizedPoint(0.36f, 0.35f),
                NormalizedPoint(0.45f, 0.4f),
            ),
        )
        val extraEnd = StrokeElement(
            id = "el_new_spark",
            characterId = "viking",
            partId = "fx.spark",
            points = listOf(NormalizedPoint(0.8f, 0.2f), NormalizedPoint(0.82f, 0.22f)),
        )

        val fStart = FrameData(elements = listOf(armStart, legStart), transform = LayerTransform(rotationDeg = 359f))
        val fEnd = FrameData(elements = listOf(legEnd, extraEnd, armEnd), transform = LayerTransform(rotationDeg = 1f))
        val result = TweenEngine.generateInBetweensDetailed(fStart, fEnd, inBetweenCount = 1, easing = TweenEasing.LINEAR)

        val armMatch = result.correspondence.matches.firstOrNull { it.startElement.partId == "viking.left_forearm" }
        assertNotNull(armMatch)
        assertEquals("el_Q", armMatch!!.endElement.id)
        assertEquals(MatchMethod.SEMANTIC_PART, armMatch.method)
        assertEquals(1, result.correspondence.addedInEnd.size)
        assertEquals("el_new_spark", result.correspondence.addedInEnd[0].id)

        // Shortest-angle wrap: midpoint between 359° and 1° must be 360° (0° mod 360), NOT 180°!
        val midRot = result.frames[0].transform.rotationDeg
        val modRot = ((midRot % 360f) + 360f) % 360f
        assertTrue("Expected angle near 0/360, got $midRot", modRot < 1f || modRot > 359f)

        // Zero-length path resampling must stay finite
        val resampled = TweenEngine.resampleByArcLength(listOf(NormalizedPoint(0.5f, 0.5f), NormalizedPoint(0.5f, 0.5f)), 5)
        assertEquals(5, resampled.size)
        assertTrue(resampled.all { it.x.isFinite() && it.y.isFinite() })

        // Hold frame preserves exact start positions
        val held = TweenEngine.generateInBetweensDetailed(fStart, fEnd, 1, TweenEasing.LINEAR, holdFrame = true)
        assertEquals(armStart.points.first().x, held.frames[0].elements.first().points.first().x, 1e-5f)
    }

    @Test
    fun m3_ambiguousGeometricMatchesAreFlaggedInsteadOfGuessed() {
        val start = listOf(
            StrokeElement(id = "s1", points = listOf(NormalizedPoint(0.5f, 0.5f), NormalizedPoint(0.55f, 0.5f))),
        )
        val end = listOf(
            StrokeElement(id = "e1", points = listOf(NormalizedPoint(0.51f, 0.5f), NormalizedPoint(0.56f, 0.5f))),
            StrokeElement(id = "e2", points = listOf(NormalizedPoint(0.51f, 0.5f), NormalizedPoint(0.56f, 0.5f))),
        )
        val report = TweenEngine.computeCorrespondence(start, end)
        assertEquals(0, report.matches.size)
        assertEquals(1, report.ambiguous.size)
        assertEquals("s1", report.ambiguous[0].startElementId)
    }

    // -------------------------------------------------------------------------
    // M4 & M5: Scenario 5 — Hierarchical skeleton, weights, attachment & 2-bone IK
    // -------------------------------------------------------------------------

    private fun buildTestArmSkeleton(): SkeletonData {
        val upper = BoneData(
            id = "upper_arm",
            name = "UpperArm",
            parentBoneId = null,
            childBoneIds = listOf("forearm"),
            restTransform = BoneTransform(localX = 0.3f, localY = 0.5f, localRotationDeg = 0f),
            poseTransform = BoneTransform(localX = 0.3f, localY = 0.5f, localRotationDeg = 0f),
            length = 0.2f,
            constraint = JointConstraint(minRotationDeg = -150f, maxRotationDeg = 150f),
        )
        val forearm = BoneData(
            id = "forearm",
            name = "Forearm",
            parentBoneId = "upper_arm",
            restTransform = BoneTransform(localX = 0f, localY = 0f, localRotationDeg = 0f),
            poseTransform = BoneTransform(localX = 0f, localY = 0f, localRotationDeg = 0f),
            length = 0.2f,
            constraint = JointConstraint(minRotationDeg = 0f, maxRotationDeg = 145f),
        )
        return SkeletonData(
            id = "sk_viking",
            name = "Viking Rig",
            bones = listOf(upper, forearm),
            ikTargets = listOf(
                IkTarget(
                    id = "ik_hand",
                    name = "RightHandIK",
                    endBoneId = "forearm",
                    targetX = 0.55f,
                    targetY = 0.65f,
                    bendClockwise = true,
                )
            ),
            rigidAttachments = listOf(
                RigidAttachment(id = "att_shield", name = "Shield", boneId = "forearm", elementId = "shield_el")
            ),
        )
    }

    @Test
    fun m4_hierarchyCycleDetectionAndJsonRoundTrip() {
        val badCycle = SkeletonData(
            id = "bad",
            bones = listOf(
                BoneData(id = "b1", name = "B1", parentBoneId = "b2"),
                BoneData(id = "b2", name = "B2", parentBoneId = "b1"),
            ),
        )
        val check = SkeletonEngine.validateHierarchy(badCycle)
        assertFalse(check.isValid)
        assertTrue(check.errors.any { it.contains("Cycle") })

        val sk = buildTestArmSkeleton()
        assertTrue(SkeletonEngine.validateHierarchy(sk).isValid)

        val proj = baseProject().copy(skeletons = listOf(sk))
        val restored = AnimationJsonSerializer.fromJson(AnimationJsonSerializer.toJson(proj))
        assertEquals(1, restored.skeletons.size)
        assertEquals(2, restored.skeletons[0].bones.size)
        assertEquals("RightHandIK", restored.skeletons[0].ikTargets[0].name)
        assertEquals("shield_el", restored.skeletons[0].rigidAttachments[0].elementId)
    }

    @Test
    fun m5_scenario5_twoBoneIkSkinWeightsAndRigidShield() {
        val sk = buildTestArmSkeleton()
        val (solvedSk, reach) = SkeletonEngine.applyIkTargets(sk)
        assertTrue(reach["ik_hand"] == true)

        val poses = SkeletonEngine.evaluateWorldPoses(solvedSk)
        val hand = poses["forearm"]!!
        val err = hypot((hand.endX - 0.55f).toDouble(), (hand.endY - 0.65f).toDouble())
        assertTrue("IK hand should reach target closely, err=$err", err < 0.02)

        // Joint limit enforcement check
        val forearmPoseRot = solvedSk.bones.first { it.id == "forearm" }.poseTransform.localRotationDeg
        assertTrue("Forearm rotation $forearmPoseRot violated [0..145]", forearmPoseRot in 0f..145f)

        // Unreachable target clamps cleanly and reports false
        val farResult = SkeletonEngine.solveTwoBoneIk(
            rootX = 0.3f, rootY = 0.5f, parentWorldRotDeg = 0f,
            upperLength = 0.2f, lowerLength = 0.2f,
            targetX = 1.5f, targetY = 0.5f,
        )
        assertFalse(farResult.isReachable)

        // Weight normalization & auto-weights check
        val armEl = StrokeElement(
            id = "arm_el",
            points = listOf(NormalizedPoint(0.32f, 0.5f), NormalizedPoint(0.50f, 0.5f), NormalizedPoint(0.68f, 0.5f)),
        )
        val binding = SkeletonEngine.computeAutoWeights(armEl, sk)
        assertTrue(binding.pointWeights.all { SkeletonEngine.areWeightsValid(it) })
        assertTrue(SkeletonEngine.normalizeWeights(listOf(BoneInfluence("a", -1f), BoneInfluence("b", Float.NaN))).isEmpty())

        // Rigid shield follows forearm transform with preserved edge length (no stretching!)
        val shield = StrokeElement(
            id = "shield_el",
            points = listOf(NormalizedPoint(0.68f, 0.45f), NormalizedPoint(0.68f, 0.55f)),
        )
        val origLen = hypot((shield.points[1].x - shield.points[0].x).toDouble(), (shield.points[1].y - shield.points[0].y).toDouble())
        val movedShield = SkeletonEngine.applyRigidAttachment(shield, solvedSk.rigidAttachments[0], solvedSk)
        val newLen = hypot((movedShield.points[1].x - movedShield.points[0].x).toDouble(), (movedShield.points[1].y - movedShield.points[0].y).toDouble())
        assertTrue("Rigid attachment stretched: $origLen -> $newLen", abs(origLen - newLen) < 1e-4)
    }

    // -------------------------------------------------------------------------
    // M6: Scenario 6 — Motion analysis, foot slide, loop seam & walk cycle clip
    // -------------------------------------------------------------------------

    @Test
    fun m6_scenario6_motionAnalysisAndWalkCycleClip() {
        val frames = listOf(
            FrameData(elements = listOf(StrokeElement(partId = "viking.left_foot", points = listOf(NormalizedPoint(0.4f, 0.8f))))),
            FrameData(elements = listOf(StrokeElement(partId = "viking.left_foot", points = listOf(NormalizedPoint(0.405f, 0.8f))))),
            FrameData(elements = listOf(StrokeElement(partId = "viking.left_foot", points = listOf(NormalizedPoint(0.48f, 0.8f))))), // slides!
            FrameData(
                transform = LayerTransform(scale = 2.0f, rotationDeg = 120f),
                elements = listOf(StrokeElement(partId = "viking.left_foot", points = listOf(NormalizedPoint(0.85f, 0.8f)))), // jump + scale + rot + seam!
            ),
        )
        val report = MotionAnalysisEngine.analyzeMotion(frames, partId = "viking.left_foot", plantedRange = 0..2, looping = true)
        val kinds = report.issues.map { it.kind }.toSet()
        assertTrue(MotionIssueKind.FOOT_SLIDE in kinds)
        assertTrue(MotionIssueKind.POSITION_JUMP in kinds)
        assertTrue(MotionIssueKind.SCALE_JUMP in kinds)
        assertTrue(MotionIssueKind.ROTATION_DISCONTINUITY in kinds)
        assertTrue(MotionIssueKind.BROKEN_LOOP_SEAM in kinds)

        val clip = MotionAnalysisEngine.createWalkCycleClip(name = "Hero Walk", frameCount = 24, fps = 12)
        assertEquals(24, clip.durationFrames)
        assertEquals(12, clip.fps)
        assertTrue(clip.loop)
        assertTrue(clip.events.any { it.kind == "CONTACT" })
        assertTrue(clip.events.any { it.kind == "PASSING" })

        val proj = baseProject(frameCount = 24).copy(animationClips = listOf(clip))
        val restored = AnimationJsonSerializer.fromJson(AnimationJsonSerializer.toJson(proj))
        assertEquals(1, restored.animationClips.size)
        assertEquals("Hero Walk", restored.animationClips[0].name)
        assertEquals(8, restored.animationClips[0].events.size)
    }

    @Test
    fun legacyProjectJsonLoadsCleanlyWithBackwardCompatibleDefaults() {
        val legacyJson = """
            {"id":"legacy","title":"Old Sketch","fps":12,"frameCount":2,"layers":[{"id":"l1","name":"L1","frames":[{"id":"f1","elements":[{"id":"s1","p":[0.1,0.2,0.3,0.4]}]}]}]}
        """.trimIndent()
        val proj = AnimationJsonSerializer.fromJson(legacyJson)
        assertEquals("Old Sketch", proj.title)
        assertTrue(proj.annotations.isEmpty())
        assertTrue(proj.skeletons.isEmpty())
        assertTrue(proj.animationClips.isEmpty())
        assertNull(proj.layers[0].frames[0].elements[0].partId)
    }
}
