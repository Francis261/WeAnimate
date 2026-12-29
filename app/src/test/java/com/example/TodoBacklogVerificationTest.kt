package com.example

import android.app.Application
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiProviderConfig
import com.example.ai.AiProviderProtocol
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistWorkingMemory
import com.example.ai.artist.AiQcGatePolicy
import com.example.ai.artist.ArtistLayerRole
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistStage
import com.example.ai.artist.ArtistStageStatus
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.ExternalToolCallingArtistProvider
import com.example.ai.artist.StudioBridgeRequest
import com.example.ai.artist.StudioToolBridge
import com.example.data.model.AnimationClip
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.BonePoseKeyframe
import com.example.data.model.BoneTransform
import com.example.data.model.ClipActionType
import com.example.data.model.FootContactInterval
import com.example.data.model.FrameData
import com.example.data.model.KeyframeEasing
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import com.example.engine.AnimationQcEngine
import com.example.engine.AnimationQcReport
import com.example.engine.CanvasRenderer
import com.example.engine.MotionAnalysisEngine
import com.example.engine.PathEditEngine
import com.example.engine.QcCategory
import com.example.engine.QcFinding
import com.example.engine.QcRubricDimension
import com.example.engine.QcSeverity
import com.example.engine.RigWeightBrushEngine
import com.example.engine.SkeletonEngine
import com.example.viewmodel.EditorViewModel
import com.example.viewmodel.StudioBridgeRuntime
import com.example.viewmodel.createLocalBridgeSession
import com.example.viewmodel.dispatchBridgeCommand
import com.example.viewmodel.revokeLocalBridgeSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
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
import kotlin.math.abs
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TodoBacklogVerificationTest {

    // ------------------------------------------------------------------
    // P0.1 — Real pole-vector two-bone IK
    // ------------------------------------------------------------------
    @Test
    fun p0_1_poleVectorSelectsElbowBendSideDeterministicallyAndPreservesLengths() {
        val len1 = 0.16f
        val len2 = 0.16f
        val rootX = 0.30f
        val rootY = 0.50f
        val targetX = 0.52f
        val targetY = 0.50f

        val resAbove = SkeletonEngine.solveTwoBoneIk(
            rootX = rootX, rootY = rootY,
            parentWorldRotDeg = 0f,
            upperLength = len1, lowerLength = len2,
            targetX = targetX, targetY = targetY,
            bendClockwise = true,
            poleX = 0.41f, poleY = 0.20f,
        )
        val resBelow = SkeletonEngine.solveTwoBoneIk(
            rootX = rootX, rootY = rootY,
            parentWorldRotDeg = 0f,
            upperLength = len1, lowerLength = len2,
            targetX = targetX, targetY = targetY,
            bendClockwise = true,
            poleX = 0.41f, poleY = 0.80f,
        )
        assertTrue(resAbove.usedPoleVector)
        assertTrue(resBelow.usedPoleVector)
        assertNotEquals(resAbove.chosenBendClockwise, resBelow.chosenBendClockwise)
        val aboveMidY = rootY + kotlin.math.sin(Math.toRadians(resAbove.upperLocalRotationDeg.toDouble())).toFloat() * len1
        val belowMidY = rootY + kotlin.math.sin(Math.toRadians(resBelow.upperLocalRotationDeg.toDouble())).toFloat() * len1
        assertTrue("Expected aboveMidY ($aboveMidY) < belowMidY ($belowMidY)", aboveMidY < belowMidY)
        assertTrue(resAbove.isReachable && resBelow.isReachable)
        val aboveMidX = rootX + kotlin.math.cos(Math.toRadians(resAbove.upperLocalRotationDeg.toDouble())).toFloat() * len1
        assertEquals(len1.toDouble(), hypot((aboveMidX - rootX).toDouble(), (aboveMidY - rootY).toDouble()), 0.005)
        assertEquals(len2.toDouble(), hypot((resAbove.endX - aboveMidX).toDouble(), (resAbove.endY - aboveMidY).toDouble()), 0.005)

        // Determinism
        val resRepeat = SkeletonEngine.solveTwoBoneIk(
            rootX = rootX, rootY = rootY,
            parentWorldRotDeg = 0f,
            upperLength = len1, lowerLength = len2,
            targetX = targetX, targetY = targetY,
            bendClockwise = true,
            poleX = 0.41f, poleY = 0.20f,
        )
        assertEquals(resAbove, resRepeat)

        // Unreachable target clamps cleanly
        val far = SkeletonEngine.solveTwoBoneIk(
            rootX = rootX, rootY = rootY,
            parentWorldRotDeg = 0f,
            upperLength = len1, lowerLength = len2,
            targetX = 0.99f, targetY = 0.50f,
            poleX = 0.60f, poleY = 0.25f,
        )
        assertFalse(far.isReachable)
        assertEquals((len1 + len2).toDouble(), hypot((far.endX - rootX).toDouble(), (far.endY - rootY).toDouble()), 0.02)

        // Save/reopen preserves pole vector on rig
        val rig = RigWeightBrushEngine.createHumanoidRig("Viking")
        val updatedRig = rig.copy(
            ikTargets = rig.ikTargets.mapIndexed { idx, t ->
                if (idx == 0) t.copy(poleX = 0.22f, poleY = 0.18f) else t
            }
        )
        val project = sampleProject(skeletons = listOf(updatedRig))
        val reopened = AnimationJsonSerializer.fromJson(AnimationJsonSerializer.toJson(project))
        assertEquals(0.22f, reopened.skeletons.first().ikTargets.first().poleX, 0.001f)
        assertEquals(0.18f, reopened.skeletons.first().ikTargets.first().poleY, 0.001f)
    }

    // ------------------------------------------------------------------
    // P0.2 — Bone-pose keyframe interpolation & rendering evaluation
    // ------------------------------------------------------------------
    @Test
    fun p0_2_poseKeyframeInterpolationShortestAngleHoldAndDeformation() {
        val baseRig = RigWeightBrushEngine.createArmRig("Arm")
        val upper = baseRig.bones.first()
        val rigged = baseRig.copy(
            ikTargets = baseRig.ikTargets.map { it.copy(enabled = false) },
            poseKeyframes = listOf(
                BonePoseKeyframe(
                    frameIndex = 0,
                    boneTransforms = mapOf(upper.id to upper.restTransform.copy(localRotationDeg = 359f)),
                    easing = KeyframeEasing.LINEAR,
                ),
                BonePoseKeyframe(
                    frameIndex = 4,
                    boneTransforms = mapOf(upper.id to upper.restTransform.copy(localRotationDeg = 1f)),
                    easing = KeyframeEasing.HOLD,
                ),
                BonePoseKeyframe(
                    frameIndex = 8,
                    boneTransforms = mapOf(upper.id to upper.restTransform.copy(localRotationDeg = 45f)),
                    easing = KeyframeEasing.LINEAR,
                ),
            ),
        )

        // Midpoint between 359° and 1° MUST take short path (~0° / 360°), NOT 180°
        val posedMid = SkeletonEngine.evaluateSkeletonAtFrame(rigged, 2, applyActiveIk = false)
        val midAngle = ((posedMid.bones.first().poseTransform.localRotationDeg % 360f) + 360f) % 360f
        assertTrue("Expected short path near 0°, got $midAngle", midAngle < 3f || midAngle > 357f)

        // HOLD key at F4 must stay locked at 1° on F6 without drifting toward 45°
        val posedHold = SkeletonEngine.evaluateSkeletonAtFrame(rigged, 6, applyActiveIk = false)
        assertEquals(1f, posedHold.bones.first().poseTransform.localRotationDeg, 0.01f)

        // Skin deformation reflects frameIndex
        val stroke = StrokeElement(
            points = listOf(NormalizedPoint(0.35f, 0.5f), NormalizedPoint(0.50f, 0.5f)),
            label = "sleeve",
        )
        val binding = SkeletonEngine.computeAutoWeights(stroke, rigged)
        val boundRig = rigged.copy(skinBindings = listOf(binding))
        val deformedF0 = CanvasRenderer.resolveDeformedElements(listOf(stroke), listOf(boundRig), frameIndex = 0)
        val deformedF8 = CanvasRenderer.resolveDeformedElements(listOf(stroke), listOf(boundRig), frameIndex = 8)
        assertNotEquals(deformedF0.first().points.last().y, deformedF8.first().points.last().y)

        // Round-trip serialization preserves pose keyframes
        val project = sampleProject(skeletons = listOf(boundRig))
        val reopened = AnimationJsonSerializer.fromJson(AnimationJsonSerializer.toJson(project))
        assertEquals(3, reopened.skeletons.first().poseKeyframes.size)
        assertEquals(KeyframeEasing.HOLD, reopened.skeletons.first().poseKeyframes[1].easing)
    }

    // ------------------------------------------------------------------
    // P0.3 — Real walk-cycle pose keyframes (not just markers)
    // ------------------------------------------------------------------
    @Test
    fun p0_3_walkCycleCreatesRealPoseKeyframesLoopSeamAndHonestUnriggedMessage() {
        val humanoid = RigWeightBrushEngine.createHumanoidRig("Hero")
        val riggedProj = sampleProject(frameCount = 24, skeletons = listOf(humanoid))
        val res = AiArtistNativeToolExecutor.executeBatch(
            initialProject = riggedProj,
            initialTask = ArtistTaskState(originalRequest = "walk", mainObjective = "walk"),
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.CREATE_ANIMATION_CLIP,
                    clipName = "Hero Walk",
                    clipActionType = "WALK",
                    frameCount = 24,
                    fps = 12,
                )
            ),
        )
        assertTrue(res.errors.isEmpty())
        val sk = res.updatedProject.skeletons.first()
        assertTrue("Expected >= 8 real pose keyframes, got ${sk.poseKeyframes.size}", sk.poseKeyframes.size >= 8)
        val clip = res.updatedProject.animationClips.first()
        assertEquals(ClipActionType.WALK, clip.actionType)
        assertEquals(2, clip.footContacts.size)

        // Arms counter-swing at contact (F0 vs F12)
        val f0 = SkeletonEngine.evaluateSkeletonAtFrame(sk, 0, applyActiveIk = false)
        val f12 = SkeletonEngine.evaluateSkeletonAtFrame(sk, 12, applyActiveIk = false)
        val lArm0 = f0.bones.first { it.id == "l_upper_arm" }.poseTransform.localRotationDeg
        val rArm0 = f0.bones.first { it.id == "r_upper_arm" }.poseTransform.localRotationDeg
        val lArm12 = f12.bones.first { it.id == "l_upper_arm" }.poseTransform.localRotationDeg
        assertTrue(lArm0 != rArm0)
        assertTrue(abs(lArm12 - lArm0) > 10f)

        // Loop start & end match cleanly
        val firstKey = sk.poseKeyframes.first()
        val lastKey = sk.poseKeyframes.last()
        assertEquals(
            firstKey.boneTransforms["l_thigh"]!!.localRotationDeg,
            lastKey.boneTransforms["l_thigh"]!!.localRotationDeg,
            0.01f,
        )

        // Thigh angles must stay near downward rest angles (~172° / -172°), NEVER wrapped/slammed to ±80°
        val lThighAngles = (0 until 24).map { f ->
            SkeletonEngine.evaluateSkeletonAtFrame(sk, f, applyActiveIk = false)
                .bones.first { it.id == "l_thigh" }.poseTransform.localRotationDeg
        }
        assertTrue("l_thigh wrapped/slammed unexpectedly: $lThighAngles", lThighAngles.all { it in 120f..230f })

        // Real QC check on the generated walk cycle MUST pass with zero foot-slide blockers
        val qc = AnimationQcEngine.evaluateProject(res.updatedProject, 0)
        assertFalse(
            "Expected zero BLOCKER findings on generated walk cycle, got: ${qc.findings}",
            qc.findings.any { it.severity == QcSeverity.BLOCKER },
        )
        assertTrue("Expected walk cycle QC to pass gate, got score=${qc.score} findings=${qc.findings}", qc.passedGate)

        // Verify swing foot visibly lifts above ground anchor during passing (F6 for r_foot, F18 for l_foot)
        val rFootGround = SkeletonEngine.evaluateWorldPoses(SkeletonEngine.evaluateSkeletonAtFrame(sk, 0, false))["r_foot"]!!.endY
        val rFootPassing = SkeletonEngine.evaluateWorldPoses(SkeletonEngine.evaluateSkeletonAtFrame(sk, 6, false))["r_foot"]!!.endY
        assertTrue("Expected right swing foot to lift cleanly (ground=$rFootGround, passing=$rFootPassing)", (rFootGround - rFootPassing) > 0.03f)

        // Unrigged walk cycle reports honestly that only markers were created
        val unriggedProj = sampleProject(frameCount = 24, skeletons = emptyList())
        val resUnrigged = AiArtistNativeToolExecutor.executeBatch(
            initialProject = unriggedProj,
            initialTask = ArtistTaskState(originalRequest = "walk", mainObjective = "walk"),
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.CREATE_ANIMATION_CLIP,
                    clipActionType = "WALK",
                    frameCount = 24,
                )
            ),
        )
        assertTrue(resUnrigged.appliedOps.joinToString().contains("markers only", ignoreCase = true))
    }

    // ------------------------------------------------------------------
    // P0.4 — Foot-contact analysis wired into project QC
    // ------------------------------------------------------------------
    @Test
    fun p0_4_footContactQcFlagsSlidingBlockerPassesStationaryAndHonestsMissingData() {
        // 1. Missing contact metadata => INFO "not evaluated" (never silent pass)
        val noMetaReport = AnimationQcEngine.evaluateProject(sampleProject(frameCount = 6), 0)
        assertTrue(noMetaReport.findings.any { it.severity == QcSeverity.INFO && it.message.contains("not evaluated", ignoreCase = true) })

        // 2. Stationary planted foot => passes with no foot slide blocker
        val stationaryFrames = List(6) {
            FrameData(
                elements = listOf(
                    StrokeElement(
                        points = listOf(NormalizedPoint(0.45f, 0.80f), NormalizedPoint(0.50f, 0.80f)),
                        partId = "l_foot",
                    )
                )
            )
        }
        val stationaryClip = AnimationClip(
            name = "Idle",
            startFrame = 0,
            endFrame = 5,
            footContacts = listOf(FootContactInterval("l_foot", 0, 5, toleranceNorm = 0.02f)),
        )
        val okProj = sampleProject(frameCount = 6, frames = stationaryFrames, clips = listOf(stationaryClip))
        val okReport = AnimationQcEngine.evaluateProject(okProj, 0)
        assertFalse(okReport.findings.any { it.severity == QcSeverity.BLOCKER && it.message.contains("Foot slide", ignoreCase = true) })

        // 3. Sliding planted foot during 0..3 => BLOCKER with exact frame range & foot id
        val slidingFrames = List(6) { f ->
            val dx = if (f <= 3) f * 0.04f else 0.30f // swings far after contact interval
            FrameData(
                elements = listOf(
                    StrokeElement(
                        points = listOf(NormalizedPoint(0.30f + dx, 0.80f), NormalizedPoint(0.35f + dx, 0.80f)),
                        partId = "l_foot",
                    )
                )
            )
        }
        val slideClip = AnimationClip(
            name = "Bad Walk",
            startFrame = 0,
            endFrame = 5,
            footContacts = listOf(FootContactInterval("l_foot", 0, 3, toleranceNorm = 0.02f)),
        )
        val badProj = sampleProject(frameCount = 6, frames = slidingFrames, clips = listOf(slideClip))
        val badReport = AnimationQcEngine.evaluateProject(badProj, 0)
        val blocker = badReport.findings.firstOrNull { it.severity == QcSeverity.BLOCKER && it.message.contains("l_foot") }
        assertNotNull(blocker)
        assertTrue(blocker!!.message.contains("F1–F4"))
        assertFalse(badReport.passedGate)

        // Swinging foot only outside planted range (0..1) passes cleanly
        val swingOnlyClip = slideClip.copy(footContacts = listOf(FootContactInterval("l_foot", 0, 1, toleranceNorm = 0.05f)))
        val swingOk = AnimationQcEngine.evaluateProject(badProj.copy(animationClips = listOf(swingOnlyClip)), 0)
        assertFalse(swingOk.findings.any { it.severity == QcSeverity.BLOCKER && it.message.contains("Foot slide") })
    }

    // ------------------------------------------------------------------
    // P0.5 — Unbypassable QC gate & stale revision rejection
    // ------------------------------------------------------------------
    @Test
    fun p0_5_qcGateCannotBeBypassedByMaxAttemptsOrStaleRevision() {
        val stage = ArtistStage(title = "Walk Keying", layerRole = ArtistLayerRole.LINE_ART, targetLayerName = "Hero", goal = "Pass QC", maxAttempts = 3)
        val blockerReport = AnimationQcReport(
            score = 40,
            passedGate = false,
            findings = listOf(QcFinding(QcCategory.MOTION, QcSeverity.BLOCKER, 2, "Foot slide on l_foot F1–F4", "Pin foot")),
            activeAnnotationCount = 0,
            motionIssueCount = 1,
            rigErrorCount = 0,
        )
        val passingReport = AnimationQcReport(
            score = 92,
            passedGate = true,
            findings = emptyList(),
            activeAnnotationCount = 0,
            motionIssueCount = 0,
            rigErrorCount = 0,
        )

        // Even at maxAttempts = 3, unresolved blocker MUST block and enter NEEDS_MANUAL_REVIEW
        val blockedAtMax = AiQcGatePolicy.evaluateStageGate(
            stage = stage,
            nextAttempts = 3,
            stageCompleteRequested = true,
            mutated = true,
            qcReport = blockerReport,
            qcDocumentRevision = 10L,
            currentDocumentRevision = 10L,
        )
        assertFalse(blockedAtMax.canAdvance)
        assertTrue(blockedAtMax.requireManualReview)
        assertEquals(ArtistStageStatus.NEEDS_MANUAL_REVIEW, blockedAtMax.nextStatus)

        // Stale QC revision MUST NOT approve a newer document edit
        val staleDecision = AiQcGatePolicy.evaluateStageGate(
            stage = stage,
            nextAttempts = 1,
            stageCompleteRequested = true,
            mutated = true,
            qcReport = passingReport,
            qcDocumentRevision = 9L,
            currentDocumentRevision = 10L,
        )
        assertFalse(staleDecision.canAdvance)
        assertFalse(staleDecision.qcIsFresh)

        // Fresh passing QC advances cleanly
        val okDecision = AiQcGatePolicy.evaluateStageGate(
            stage = stage,
            nextAttempts = 1,
            stageCompleteRequested = true,
            mutated = true,
            qcReport = passingReport,
            qcDocumentRevision = 10L,
            currentDocumentRevision = 10L,
        )
        assertTrue(okDecision.canAdvance)
        assertEquals(ArtistStageStatus.COMPLETED, okDecision.nextStatus)
        assertFalse(AiQcGatePolicy.canFinalizeTask(listOf(stage.copy(status = ArtistStageStatus.NEEDS_MANUAL_REVIEW)), passingReport, 10L, 10L))
    }

    // ------------------------------------------------------------------
    // P1.1 — StudioToolBridge session lifecycle & production ViewModel caller
    // ------------------------------------------------------------------
    @Test
    fun p1_1_bridgeSessionLifecycleIsolationAndProductionDispatchWithUndo() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = EditorViewModel(app)
        val project = vm.uiState.value.project ?: sampleProject()
        if (vm.uiState.value.project == null) return

        // Create session via production ViewModel helper
        val session = vm.createLocalBridgeSession()
        assertNotNull(session)
        assertTrue(StudioBridgeRuntime.activeSession?.projectId == project.id)

        // 1. Inspect succeeds
        val inspect = vm.dispatchBridgeCommand(
            StudioBridgeRequest("studio.inspect", session!!.token, projectId = project.id)
        )
        assertTrue(inspect.ok)

        // 2. Draw native stroke via production entry point & verify Undo restores
        val beforeCount = vm.uiState.value.project!!.layers.first().frames.first().elements.size
        val drawResp = vm.dispatchBridgeCommand(
            StudioBridgeRequest(
                command = "studio.draw_stroke",
                sessionToken = session.token,
                projectId = project.id,
                params = JSONObject().put(
                    "points",
                    JSONArray()
                        .put(JSONObject().put("x", 0.2).put("y", 0.3))
                        .put(JSONObject().put("x", 0.7).put("y", 0.3)),
                ).put("label", "Bridge Axe"),
            )
        )
        assertTrue(drawResp.ok)
        val afterCount = vm.uiState.value.project!!.layers.first().frames.first().elements.size
        assertEquals(beforeCount + 1, afterCount)
        vm.undo()
        assertEquals(beforeCount, vm.uiState.value.project!!.layers.first().frames.first().elements.size)

        // 3. Project isolation denies another projectId
        val wrongProject = vm.dispatchBridgeCommand(
            StudioBridgeRequest("studio.inspect", session.token, projectId = "other-project-id")
        )
        assertFalse(wrongProject.ok)
        assertTrue(wrongProject.message.contains("isolation", ignoreCase = true))

        // 4. Schema mismatch, oversized payload, path traversal rejected
        assertFalse(vm.dispatchBridgeCommand(StudioBridgeRequest("studio.inspect", session.token, schemaVersion = 99)).ok)
        val hugeParams = JSONObject().put("blob", "x".repeat(StudioToolBridge.MAX_PAYLOAD_BYTES + 128))
        assertFalse(vm.dispatchBridgeCommand(StudioBridgeRequest("studio.inspect", session.token, params = hugeParams)).ok)
        assertFalse(vm.dispatchBridgeCommand(StudioBridgeRequest("studio.inspect", session.token, params = JSONObject().put("path", "../etc/passwd"))).ok)

        // 5. Expired & revoked sessions rejected
        val expired = session.copy(expiresAtMs = 1L)
        assertFalse(StudioToolBridge.dispatchWithSession(project, StudioBridgeRequest("studio.inspect", session.token), expired, nowMs = 10_000L).ok)
        vm.revokeLocalBridgeSession()
        assertFalse(vm.dispatchBridgeCommand(StudioBridgeRequest("studio.inspect", session.token)).ok)
    }

    // ------------------------------------------------------------------
    // P1.2 / P2.3 — Working memory persistence & recovery
    // ------------------------------------------------------------------
    @Test
    fun p1_2_workingMemoryPersistsManualReviewQcRevisionAndOpDeduplication() {
        val dir = File(ApplicationProvider.getApplicationContext<Application>().cacheDir, "test_artist_mem_${System.nanoTime()}")
        try {
            val task = ArtistTaskState(
                originalRequest = "Viking attack",
                mainObjective = "Animate Viking strike",
                stages = listOf(
                    ArtistStage(title = "Key Poses", layerRole = ArtistLayerRole.LINE_ART, targetLayerName = "Hero", goal = "Keys", status = ArtistStageStatus.COMPLETED),
                    ArtistStage(title = "QC", layerRole = ArtistLayerRole.POLISH, targetLayerName = "Hero", goal = "Verify", status = ArtistStageStatus.NEEDS_MANUAL_REVIEW, attempts = 3),
                ),
                executedOpSignatures = setOf("sig_abc123"),
                lastQcDocumentRevision = 42L,
            )
            AiArtistWorkingMemory.save(dir, task)
            val loaded = AiArtistWorkingMemory.load(dir)
            assertNotNull(loaded)
            assertEquals(42L, loaded!!.lastQcDocumentRevision)
            assertEquals(ArtistStageStatus.NEEDS_MANUAL_REVIEW, loaded.stages[1].status)
            assertTrue("sig_abc123" in loaded.executedOpSignatures)
        } finally {
            dir.deleteRecursively()
        }
    }

    // ------------------------------------------------------------------
    // P1.3 — Evidence-based inspection rubric
    // ------------------------------------------------------------------
    @Test
    fun p1_3_rubricReturnsAllDimensionsAndHonestUnevaluatedFootContact() {
        val rubric = AnimationQcEngine.evaluateRubric(sampleProject(), 0)
        assertEquals(QcRubricDimension.entries.size, rubric.size)
        val footItem = rubric.first { it.dimension == QcRubricDimension.FOOT_CONTACT }
        assertFalse(footItem.evaluated)
        assertEquals(0f, footItem.confidence, 0.001f)
    }

    // ------------------------------------------------------------------
    // P1.4 — Provider parity mocked contract tests (OpenAI & Anthropic)
    // ------------------------------------------------------------------
    @Test
    fun p1_4_providerParityHandlesVisionMalformedJsonAndCancellation() = runBlocking {
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val validStepJson = """
            {"observation":"Clear canvas","critique":"Good","detectedIssues":[],"correctionsNote":"","decisionNote":"Start","tools":[{"tool":"CREATE_LAYER","layerName":"Hero"}],"stageComplete":false,"taskFinished":false}
        """.trimIndent()

        val configs = listOf(
            AiProviderConfig(id = "oa", name = "OpenAI", protocol = AiProviderProtocol.OPENAI_COMPATIBLE, baseUrl = "https://api.openai.com/v1", supportsVision = true, requiresApiKey = true),
            AiProviderConfig(id = "an", name = "Anthropic", protocol = AiProviderProtocol.ANTHROPIC, baseUrl = "https://api.anthropic.com/v1", supportsVision = true, requiresApiKey = true),
            AiProviderConfig(id = "nv", name = "TextOnly", protocol = AiProviderProtocol.OPENAI_COMPATIBLE, baseUrl = "https://example.invalid/v1", supportsVision = false, requiresApiKey = true),
        )

        configs.forEach { cfg ->
            var sawBitmap: Boolean? = null
            val provider = ExternalToolCallingArtistProvider(cfg, "model-x", "test-key") { _, _, _, _, _, b ->
                sawBitmap = b != null
                validStepJson
            }
            val resp = provider.executeArtistStep("mem", "snap", bmp, "goal")
            assertEquals(cfg.supportsVision, sawBitmap)
            assertEquals(1, resp.toolCalls.size)
            assertEquals(ArtistNativeToolKind.CREATE_LAYER, resp.toolCalls.first().tool)

            // Readiness validation without key
            assertNotNull(ExternalToolCallingArtistProvider.validateProviderReady(cfg, ""))
        }

        // Malformed response surfaces an honest error so the orchestrator retries rather than silently passing
        val badProvider = ExternalToolCallingArtistProvider(configs.first(), "model-x", "test-key") { _, _, _, _, _, _ ->
            "NOT VALID JSON {{{{"
        }
        var caughtMalformed = false
        try {
            badProvider.executeArtistStep("mem", "snap", null, "goal")
        } catch (_: Exception) {
            caughtMalformed = true
        }
        assertTrue(caughtMalformed)

        // Cancellation propagates cleanly
        val cancelProvider = ExternalToolCallingArtistProvider(configs.first(), "model-x", "test-key") { _, _, _, _, _, _ ->
            throw CancellationException("user cancelled")
        }
        var cancelled = false
        try {
            cancelProvider.executeArtistStep("mem", "snap", null, "goal")
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        bmp.recycle()
    }

    // ------------------------------------------------------------------
    // P2.1 — Stable path-point identity & stale-reference rejection
    // ------------------------------------------------------------------
    @Test
    fun p2_1_stablePointIdsSurviveInsertAndRejectStaleRefsAndRoundTripJson() {
        val raw = StrokeElement(
            id = "beard_1",
            points = listOf(
                NormalizedPoint(0.2f, 0.2f, 0.8f),
                NormalizedPoint(0.5f, 0.3f, 1.0f),
                NormalizedPoint(0.8f, 0.2f, 0.6f),
            ),
        )
        val el = PathEditEngine.assignStablePointIds(raw)
        val targetId = el.points[2].pointId
        val revBefore = PathEditEngine.computePathRevision(el)

        // Insert a midpoint at index 0 -> shifts target from index 2 to index 3
        val inserted = PathEditEngine.insertPoint(el, 0)
        assertEquals(4, inserted.points.size)

        // Stale index edit using old revision MUST be rejected
        val staleIdxRes = PathEditEngine.movePointChecked(
            element = inserted,
            pointIndex = 2,
            newX = 0.9f,
            newY = 0.9f,
            expectedRevision = revBefore,
        )
        assertFalse(staleIdxRes.applied)

        // Stable pointId edit hits the INTENDED point (now at index 3)
        val idRes = PathEditEngine.movePointById(inserted, targetId, 0.85f, 0.25f)
        assertTrue(idRes.applied)
        assertEquals(0.85f, idRes.element.points[3].x, 0.001f)
        assertEquals(0.6f, idRes.element.points[3].pressure, 0.001f)

        // Unknown/deleted pointId rejected
        val deleted = PathEditEngine.deletePointById(idRes.element, targetId)
        assertTrue(deleted.applied)
        assertFalse(PathEditEngine.movePointById(deleted.element, targetId, 0.1f, 0.1f).applied)

        // Optional "pids" JSON round-trip
        val proj = sampleProject(frames = listOf(FrameData(elements = listOf(deleted.element))))
        val reopened = AnimationJsonSerializer.fromJson(AnimationJsonSerializer.toJson(proj))
        assertEquals(
            deleted.element.points.map { it.pointId },
            reopened.layers.first().frames.first().elements.first().points.map { it.pointId },
        )
    }

    private fun sampleProject(
        frameCount: Int = 4,
        frames: List<FrameData>? = null,
        skeletons: List<com.example.data.model.SkeletonData> = emptyList(),
        clips: List<AnimationClip> = emptyList(),
    ): ProjectData {
        val layerFrames = frames ?: List(frameCount) {
            FrameData(
                elements = listOf(
                    StrokeElement(points = listOf(NormalizedPoint(0.3f, 0.3f), NormalizedPoint(0.6f, 0.6f)), label = "body")
                )
            )
        }
        return ProjectData(
            title = "Backlog Test Project",
            fps = 12,
            frameCount = layerFrames.size,
            layers = listOf(LayerData(name = "Hero", frames = layerFrames)),
            skeletons = skeletons,
            animationClips = clips,
        )
    }
}
