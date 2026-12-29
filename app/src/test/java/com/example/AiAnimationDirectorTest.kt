package com.example

import com.example.ai.artist.AnimationTaskManager
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistLayerRole
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPlanResponse
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistStage
import com.example.ai.artist.ArtistViewportMode
import com.example.ai.artist.director.AiAnimationDirector
import com.example.ai.artist.director.AiAnimationPlanner
import com.example.ai.artist.director.AiFrameManager
import com.example.ai.artist.director.AiLayerManager
import com.example.ai.artist.director.AiRecoveryManager
import com.example.ai.artist.director.AiVisualContextEngine
import com.example.ai.artist.director.AiWorkspaceAwareness
import com.example.ai.artist.director.AnimationPlan
import com.example.ai.artist.director.AnimationPosePhase
import com.example.ai.artist.director.ContinuityDefectKind
import com.example.ai.artist.director.DirectorActionKind
import com.example.ai.artist.director.DirectorCompletionStatus
import com.example.ai.artist.director.OperationPhase
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import org.junit.After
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
import java.io.File
import java.nio.file.Files
import kotlin.math.sin

/**
 * Unit, integration, and end-to-end deterministic tests for the AI Animation Director
 * subsystem (`com.example.ai.artist.director`).
 *
 * NOTE: Exercises the real production director, planner, task manager, layer/frame managers,
 * visual context engine, renderer, QC engine, working memory, and recovery manager.
 * Does NOT invoke a live cloud LLM.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiAnimationDirectorTest {

    private val ninjaPrompt =
        "Create an eight-frame running animation of a ninja character wearing a red outfit. " +
            "Maintain consistent character proportions. Organize the animation using appropriate layers. " +
            "Complete the body movement first, then animate the hair and clothing. " +
            "Use previous-frame references to maintain continuity. Add appropriate motion effects " +
            "and review the complete animation."

    @After
    fun tearDown() {
        AiVisualContextEngine.clearCache()
    }

    private fun blankProject(frameCount: Int = 8, title: String = "Director Test"): ProjectData =
        ProjectData(
            title = title,
            frameCount = frameCount,
            fps = 12,
            backgroundColorArgb = 0xFF141824L,
            layers = listOf(
                LayerData(
                    name = "Background",
                    frames = List(frameCount) { FrameData() },
                    isBackgroundFill = true,
                    backgroundGradientTopArgb = 0xFF1B2440L,
                    backgroundGradientBottomArgb = 0xFF0E111DL,
                )
            ),
        )

    private fun makeTempDir(): File =
        Files.createTempDirectory("weanimate_director_test_").toFile().apply { deleteOnExit() }

    private fun bodyElementsForFrame(fi: Int, cx: Float = 0.50f, scale: Float = 1f, colorHex: String = "#D62828"): List<ArtistElementSpec> {
        val bob = sin(fi * Math.PI / 2.0).toFloat() * 0.025f
        val stride = sin(fi * Math.PI / 4.0).toFloat() * 0.07f
        val h = 0.14f * scale
        val w = 0.075f * scale
        return listOf(
            ArtistElementSpec(
                shape = "OVAL",
                colorHex = "#11131A",
                fillHex = "#F2D5B1",
                filled = true,
                strokeWidth = 0.008f,
                label = "ninja_head",
                characterId = "char_ninja",
                points = listOf(ArtistPoint(cx - 0.03f * scale, 0.30f + bob), ArtistPoint(cx + 0.03f * scale, 0.37f + bob)),
            ),
            ArtistElementSpec(
                shape = "RECT",
                colorHex = "#11131A",
                fillHex = colorHex,
                filled = true,
                strokeWidth = 0.008f,
                label = "ninja_torso",
                characterId = "char_ninja",
                points = listOf(ArtistPoint(cx - w / 2f, 0.38f + bob), ArtistPoint(cx + w / 2f, 0.38f + bob + h)),
            ),
            ArtistElementSpec(
                shape = "LINE",
                colorHex = colorHex,
                strokeWidth = 0.018f,
                label = "ninja_front_leg",
                characterId = "char_ninja",
                points = listOf(ArtistPoint(cx, 0.38f + bob + h), ArtistPoint(cx + stride, 0.68f)),
            ),
            ArtistElementSpec(
                shape = "LINE",
                colorHex = "#1B1E28",
                strokeWidth = 0.018f,
                label = "ninja_back_leg",
                characterId = "char_ninja",
                points = listOf(ArtistPoint(cx, 0.38f + bob + h), ArtistPoint(cx - stride, 0.68f)),
            ),
        )
    }

    private fun simpleStrokeElements(x: Float, y: Float, colorHex: String = "#D62828", label: String = "part"): List<ArtistElementSpec> =
        listOf(
            ArtistElementSpec(
                shape = "PATH",
                colorHex = colorHex,
                strokeWidth = 0.014f,
                label = "${label}_main",
                characterId = "char_ninja",
                points = listOf(ArtistPoint(x, y), ArtistPoint(x + 0.06f, y + 0.02f), ArtistPoint(x + 0.12f, y - 0.01f)),
            ),
            ArtistElementSpec(
                shape = "PATH",
                colorHex = colorHex,
                strokeWidth = 0.010f,
                label = "${label}_detail",
                characterId = "char_ninja",
                points = listOf(ArtistPoint(x + 0.01f, y + 0.03f), ArtistPoint(x + 0.07f, y + 0.04f), ArtistPoint(x + 0.11f, y + 0.02f)),
            ),
            ArtistElementSpec(
                shape = "PATH",
                colorHex = colorHex,
                strokeWidth = 0.008f,
                label = "${label}_edge",
                characterId = "char_ninja",
                points = listOf(ArtistPoint(x + 0.02f, y - 0.02f), ArtistPoint(x + 0.08f, y - 0.01f)),
            ),
        )

    @Test
    fun planner_createsStructuredDependencyAwareRunningNinjaPlan_andRoundTripsJson() {
        val project = blankProject(frameCount = 4) // smaller than requested 8 frames
        val plan = AiAnimationPlanner.createPlan(ninjaPrompt, project)

        assertEquals(DirectorActionKind.RUN, plan.actionKind)
        assertEquals(8, plan.totalFrames)
        assertTrue(plan.paletteHexes.contains("#D62828"))
        assertEquals("Ninja", plan.characters.first().name)

        val compIds = plan.components.map { it.id }
        assertTrue(compIds.containsAll(listOf("comp_body", "comp_hair", "comp_clothing", "comp_fx", "comp_review")))

        // Run pose principles present
        val bodyComp = plan.components.first { it.id == "comp_body" }
        assertEquals(8, bodyComp.poses.size)
        assertTrue(bodyComp.poses.any { it.phase == AnimationPosePhase.CONTACT })
        assertTrue(bodyComp.poses.any { it.phase == AnimationPosePhase.DOWN })
        assertTrue(bodyComp.poses.any { it.phase == AnimationPosePhase.PASSING })
        assertTrue(bodyComp.poses.any { it.phase == AnimationPosePhase.UP })
        assertTrue(bodyComp.poses.any { it.phase == AnimationPosePhase.OPPOSITE_CONTACT })

        // Dependency gate: initially ONLY comp_body is runnable
        val runnableInit = AiAnimationPlanner.getRunnableComponents(plan)
        assertEquals(listOf("comp_body"), runnableInit.map { it.id })

        // Once body is technically complete, hair & clothing become runnable & share parallel-safe group
        val bodyDonePlan = plan.copy(
            components = plan.components.map {
                if (it.id == "comp_body") it.copy(status = DirectorCompletionStatus.TECHNICALLY_COMPLETE) else it
            }
        )
        val runnableAfterBody = AiAnimationPlanner.getRunnableComponents(bodyDonePlan)
        assertEquals(listOf("comp_hair", "comp_clothing"), runnableAfterBody.map { it.id })
        assertEquals(listOf("comp_clothing"), AiAnimationPlanner.getParallelReadyIds(bodyDonePlan, runnableAfterBody.first()))

        // JSON schema round-trip
        val restored = AnimationPlan.fromJson(AnimationPlan.toJson(plan))
        assertEquals(plan.planId, restored.planId)
        assertEquals(plan.totalFrames, restored.totalFrames)
        assertEquals(plan.components.size, restored.components.size)
        assertEquals(plan.layerSpecs.size, restored.layerSpecs.size)
        assertEquals(AnimationPlan.CURRENT_SCHEMA_VERSION, restored.schemaVersion)
    }

    @Test
    fun planner_mergeWithModelPlan_preservesCompletedWorkAndOriginalObjective() {
        val project = blankProject(8)
        val base = AiAnimationPlanner.createPlan(ninjaPrompt, project).let { p ->
            p.copy(
                components = p.components.map {
                    if (it.id == "comp_body") it.copy(status = DirectorCompletionStatus.ACCEPTED) else it
                }
            )
        }
        val modelPlan = ArtistPlanResponse(
            mainObjective = "Completely different objective",
            styleNotes = "Cel shaded anime",
            paletteHexes = listOf("#FFE066"),
            completionCriteria = listOf("Crisp linework"),
            stages = listOf(
                ArtistStage(title = "Weapon", layerRole = ArtistLayerRole.DETAILS, targetLayerName = "Kunai Prop", goal = "Draw trailing kunai"),
            ),
            summary = "Add kunai detail",
        )
        val merged = AiAnimationPlanner.mergeWithModelPlan(base, modelPlan)
        assertEquals(base.objective, merged.objective)
        assertEquals(
            DirectorCompletionStatus.ACCEPTED,
            merged.components.first { it.id == "comp_body" }.status,
        )
        assertTrue(merged.paletteHexes.contains("#FFE066"))
        assertTrue(merged.components.any { it.targetLayerName == "Kunai Prop" })
    }

    @Test
    fun workspaceAwareness_revisionConflicts_andFrameManager() {
        val userLayer = LayerData(
            name = "User Sketch",
            frames = listOf(FrameData(elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.4f, 0.4f)))))),
        )
        val lockedLayer = LayerData(name = "Locked BG", isLocked = true, frames = listOf(FrameData()))
        val project = ProjectData(title = "WS Test", frameCount = 1, layers = listOf(userLayer, lockedLayer))

        // Frame manager extends cels without duplicating layers
        val extended = AiFrameManager.ensureCelExists(project, userLayer.id, targetFrameIndex = 5)
        assertEquals(6, extended.frameCount)
        assertEquals(2, extended.layers.size)
        assertEquals(6, extended.layers[0].frames.size)

        // Revision conflicts
        assertEquals("LAYER_MISSING", AiWorkspaceAwareness.detectRevisionConflict(1L, 1L, "missing_id", extended)?.code)
        assertEquals("LAYER_LOCKED", AiWorkspaceAwareness.detectRevisionConflict(1L, 1L, lockedLayer.id, extended)?.code)
        assertEquals("STALE_REVISION", AiWorkspaceAwareness.detectRevisionConflict(2L, 5L, userLayer.id, extended)?.code)
        assertNull(AiWorkspaceAwareness.detectRevisionConflict(5L, 5L, userLayer.id, extended))

        // Live workspace snapshot
        val ws = AiWorkspaceAwareness.getAnimationWorkspaceState(
            project = extended,
            task = null,
            plan = null,
            currentFrameIndex = 2,
            activeLayerIndex = 0,
            projectRevision = 5L,
        )
        assertEquals(extended.id, ws.projectId)
        assertEquals(5L, ws.projectRevision)
        assertEquals(2, ws.currentFrameIndex)
        assertEquals(2, ws.layers.size)
        assertEquals(listOf(0), ws.layers[0].populatedFrames)
    }

    @Test
    fun visualContextEngine_cacheAndContinuityDefectDetection() {
        val badFrames = listOf(
            FrameData(elements = listOf(StrokeElement(colorArgb = 0xFFD62828L, points = listOf(NormalizedPoint(0.2f, 0.3f), NormalizedPoint(0.28f, 0.50f))))),
            FrameData(), // MISSING_FRAME_GAP at F2
            FrameData(elements = listOf(StrokeElement(colorArgb = 0xFF00FF00L, points = listOf(NormalizedPoint(0.75f, 0.70f), NormalizedPoint(0.95f, 0.99f))))), // jump + color shift + scale drift
        )
        val l1 = LayerData(name = "Ninja", frames = badFrames)
        val l2 = LayerData(name = "Ninja 2", frames = List(3) { FrameData() }) // duplicate normalized name
        val project = ProjectData(title = "Cont Test", frameCount = 3, layers = listOf(l1, l2))

        val report = AiVisualContextEngine.analyzeContinuity(project, l1.id, projectRevision = 1L)
        val kinds = report.defects.map { it.kind }.toSet()
        assertTrue("Expected missing gap defect, got $kinds", ContinuityDefectKind.MISSING_FRAME_GAP in kinds)
        assertTrue("Expected position jump defect, got $kinds", ContinuityDefectKind.POSITION_JUMP in kinds)
        assertTrue("Expected color shift defect, got $kinds", ContinuityDefectKind.COLOR_SHIFT in kinds)
        assertTrue("Expected duplicate layer warning, got $kinds", ContinuityDefectKind.DUPLICATE_LAYER in kinds)
        assertTrue(report.hasBlockers)

        // LRU preview cache hit verification
        val (_, cachedFirst) = AiVisualContextEngine.getOrRenderPreview(project, 0, revision = 1L, layerId = l1.id, mode = ArtistViewportMode.SINGLE_LAYER)
        val (_, cachedSecond) = AiVisualContextEngine.getOrRenderPreview(project, 0, revision = 1L, layerId = l1.id, mode = ArtistViewportMode.SINGLE_LAYER)
        assertFalse(cachedFirst)
        assertTrue(cachedSecond)
    }

    @Test
    fun recoveryManager_rollbackRemovesOnlyAiContentAndPreservesUserLayers() {
        val memDir = makeTempDir()
        val userEl = StrokeElement(points = listOf(NormalizedPoint(0.1f, 0.1f), NormalizedPoint(0.2f, 0.2f)))
        val userLayer = LayerData(name = "My Hand-Drawn Sketch", frames = List(4) { FrameData(elements = listOf(userEl)) })
        val project = ProjectData(title = "Rollback Test", frameCount = 4, layers = listOf(userLayer))

        val (initSession, sizedProj) = AiAnimationDirector.initializeSession(
            userRequest = "Create a 4-frame running ninja",
            project = project,
            projectRevision = 1L,
            memoryDir = memDir,
        )
        // AI creates Ninja Body layer and draws F1
        val step = AiAnimationDirector.executeDirectedStep(
            session = initSession,
            project = sizedProj,
            liveRevision = 1L,
            toolCalls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "Ninja Body",
                    layerRole = "BASE_COLOR",
                    frameIndex = 0,
                    operationId = "rb_f0",
                    elements = bodyElementsForFrame(0),
                )
            ),
            memoryDir = memDir,
        )
        assertEquals(2, step.project.layers.size)
        assertTrue(step.session.task.aiAuthoredLayerIds.isNotEmpty())

        // Rollback removes AI layer but strictly preserves user layer and its stroke!
        val (restoredPair, rbResult) = AiAnimationDirector.rollbackAiTask(memDir, step.project, step.session)
        val (restoredProj, _) = restoredPair
        assertTrue(rbResult.succeeded)
        assertEquals(1, restoredProj.layers.size)
        assertEquals(userLayer.id, restoredProj.layers[0].id)
        assertEquals(userEl.id, restoredProj.layers[0].frames[0].elements[0].id)
        assertTrue(rbResult.preservedUserLayerIds.contains(userLayer.id))
    }

    @Test
    fun e2e_runningNinja_8Frames_continuity_interruption_rename_timeout_andExistingLayer() {
        val memDir = makeTempDir()
        // Pre-existing project already contains a Background + an existing "Ninja Body" layer!
        val preExistingBody = LayerData(name = "Ninja Body", frames = List(4) { FrameData() })
        val userManualLayer = LayerData(
            name = "User Marker Prop",
            frames = List(4) { FrameData(elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.05f, 0.90f), NormalizedPoint(0.10f, 0.90f))))) },
        )
        val startProj = blankProject(frameCount = 4).copy(layers = blankProject(4).layers + preExistingBody + userManualLayer)

        var (session, project) = AiAnimationDirector.initializeSession(
            userRequest = ninjaPrompt,
            project = startProj,
            projectRevision = 1L,
            memoryDir = memDir,
        )
        var rev = 1L

        // 1. Timeline auto-expanded to 8 frames, pre-existing "Ninja Body" reused (NO duplicate!)
        assertEquals(8, project.frameCount)
        assertEquals(3, project.layers.size)
        val bodyLayerId = preExistingBody.id
        assertEquals(
            bodyLayerId,
            session.plan.layerSpecs.first { it.specId == "ls_body" }.boundLayerId,
        )

        // 2. Draw Body F1..F4 (first half) — verify previous-frame summary supplied on F2+
        for (fi in 0..3) {
            val res = AiAnimationDirector.executeDirectedStep(
                session = session,
                project = project,
                liveRevision = rev,
                toolCalls = listOf(
                    ArtistNativeToolCall(
                        tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                        layerName = "Ninja Body",
                        frameIndex = fi,
                        operationId = "ninja_body_f$fi",
                        elements = bodyElementsForFrame(fi),
                    )
                ),
                memoryDir = memDir,
                renderPreviewBitmaps = (fi == 1), // verify real onion-skin bitmap rendered on F2
                markFrameDrawingComplete = true,
            )
            session = res.session
            project = res.project
            rev = session.task.projectRevision
            assertEquals(OperationPhase.VERIFIED, res.verification?.phase)
            if (fi == 1) {
                assertNotNull("Expected previous-frame summary on F2", res.adjacentPreview?.previousSummary)
                assertNotNull("Expected real onion-skin bitmap on F2", res.adjacentPreview?.onionSkinBitmap)
            }
        }

        // 3. Simulate tool timeout / duplicate retry on F4 (identical operationId)
        val dupRetry = AiAnimationDirector.executeDirectedStep(
            session = session,
            project = project,
            liveRevision = rev,
            toolCalls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerId = bodyLayerId,
                    frameIndex = 3,
                    operationId = "ninja_body_f3",
                    elements = bodyElementsForFrame(3),
                )
            ),
            memoryDir = memDir,
        )
        assertEquals(OperationPhase.SKIPPED_DUPLICATE, dupRetry.verification?.phase)
        assertEquals(
            "Duplicate retry must NOT add extra elements on F4",
            4,
            dupRetry.project.layers.first { it.id == bodyLayerId }.frames[3].elements.size,
        )

        // 4. Simulate user renaming "Ninja Body" -> "Main Hero Ninja" AND app interruption/restart!
        val renamedProj = dupRetry.project.copy(
            layers = dupRetry.project.layers.map {
                if (it.id == bodyLayerId) it.copy(name = "Main Hero Ninja") else it
            }
        )
        rev += 1L
        val resumed = AiAnimationDirector.resumeAnimationTask(memDir, renamedProj, rev)
        assertNotNull("Director session must recover from disk", resumed)
        session = resumed!!
        project = renamedProj

        // Verify next directive skips completed F1-F4 and targets F5 on the renamed layer's stable ID!
        val (syncedAfterResume, dirF5) = AiAnimationDirector.prepareNextStepDirective(
            session = session,
            project = project,
            liveRevision = rev,
            editorFrameIndex = 0, // stale UI frame!
        )
        session = syncedAfterResume
        assertEquals(bodyLayerId, dirF5.targetLayerId)
        assertEquals("Main Hero Ninja", dirF5.targetLayerName)
        assertEquals(4, dirF5.targetFrameIndex) // F5 (0-based 4)

        // 5. Complete Body F5..F8 (inject a deliberate position jump on F6 to test correction loop!)
        for (fi in 4..7) {
            val badJumpCx = if (fi == 5) 0.90f else 0.50f
            val res = AiAnimationDirector.executeDirectedStep(
                session = session,
                project = project,
                liveRevision = rev,
                toolCalls = listOf(
                    ArtistNativeToolCall(
                        tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                        layerName = "Ninja Body", // model still says old name!
                        frameIndex = fi,
                        operationId = "ninja_body_f$fi",
                        elements = bodyElementsForFrame(fi, cx = badJumpCx),
                    )
                ),
                memoryDir = memDir,
                markFrameDrawingComplete = true,
            )
            session = res.session
            project = res.project
            rev = session.task.projectRevision
        }
        // Still only 3 layers total (no duplicate created despite rename!)
        assertEquals(3, project.layers.size)
        assertEquals(8, AnimationTaskManager.populatedFrameIndices(project.layers.first { it.id == bodyLayerId }).size)

        // 6. Visual review catches the deliberate jump on F6!
        val (afterJumpReview, jumpEval) = AiAnimationDirector.runVisualReviewAndAdvance(session, project, rev, memDir)
        assertFalse("Injected jump must prevent ACCEPTED status", jumpEval.overallPassed)
        assertTrue(jumpEval.defectSummary.any { it.contains("jump", ignoreCase = true) })
        assertEquals(DirectorCompletionStatus.NEEDS_REVIEW, afterJumpReview.overallStatus)
        session = afterJumpReview

        // 7. Apply targeted correction on F6 (replace F6 elements with aligned pose)
        val correctedProj = project.copy(
            layers = project.layers.map { l ->
                if (l.id != bodyLayerId) l
                else l.copy(
                    frames = l.frames.mapIndexed { idx, f ->
                        if (idx != 5) f else f.copy(
                            elements = bodyElementsForFrame(5, cx = 0.50f).map { spec ->
                                StrokeElement(
                                    colorArgb = 0xFFD62828L,
                                    points = spec.points.map { NormalizedPoint(it.x, it.y) },
                                    label = spec.label,
                                    characterId = spec.characterId,
                                )
                            }
                        )
                    }
                )
            }
        )
        project = correctedProj
        rev += 1L

        // 8. Complete Hair, Clothing, and FX layers (each reused across all 8 frames!)
        for ((layerName, role, color) in listOf(
            Triple("Ninja Hair", "SECONDARY_MOTION", "#1B1E28"),
            Triple("Ninja Clothing", "SECONDARY_MOTION", "#D62828"),
            Triple("Motion FX", "FX", "#E2E8F0"),
        )) {
            val createOnce = AiAnimationDirector.executeDirectedStep(
                session = session,
                project = project,
                liveRevision = rev,
                toolCalls = listOf(
                    ArtistNativeToolCall(
                        tool = ArtistNativeToolKind.CREATE_LAYER,
                        layerName = layerName,
                        layerRole = role,
                        layerPurpose = role,
                        characterId = "char_ninja",
                        operationId = "create_$layerName",
                    )
                ),
                memoryDir = memDir,
            )
            session = createOnce.session
            project = createOnce.project
            rev = session.task.projectRevision
            val createdId = createOnce.execOutcome.createdLayerIds.firstOrNull()
                ?: project.layers.first { it.name.equals(layerName, ignoreCase = true) }.id

            for (fi in 0..7) {
                val res = AiAnimationDirector.executeDirectedStep(
                    session = session,
                    project = project,
                    liveRevision = rev,
                    toolCalls = listOf(
                        ArtistNativeToolCall(
                            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                            layerId = createdId,
                            layerName = layerName,
                            layerPurpose = role,
                            frameIndex = fi,
                            operationId = "${layerName}_f$fi",
                            elements = simpleStrokeElements(0.45f, 0.35f + fi * 0.005f, colorHex = color, label = layerName),
                        )
                    ),
                    memoryDir = memDir,
                    markFrameDrawingComplete = true,
                )
                session = res.session
                project = res.project
                rev = session.task.projectRevision
                assertTrue(
                    "Step $layerName F${fi + 1} failed: dirComp=${res.directive.component?.id} dirFrame=${res.directive.targetFrameIndex} dirLayer=${res.directive.targetLayerId} createdId=$createdId ver=${res.verification?.phase}:${res.verification?.verified}:${res.verification?.discrepancyNote} errs=${res.execOutcome.errors} drawn=${res.session.plan.components.map { "${it.id}:${it.drawnCompleteFrames.size}" }}",
                    res.verification?.verified == true && res.execOutcome.errors.isEmpty(),
                )
            }
        }

        // Exact layer count: Background + Ninja Body (renamed) + User Marker Prop + Hair + Clothing + Motion FX = 6
        assertEquals("Zero duplicate layers allowed", 6, project.layers.size)
        assertTrue("User manual prop preserved", project.layers.any { it.id == userManualLayer.id && it.frames[0].elements.isNotEmpty() })

        // 9. Final visual review passes all 3 pillars and transitions to ACCEPTED!
        val (finalSession, finalEval) = AiAnimationDirector.runVisualReviewAndAdvance(session, project, rev, memDir)
        assertTrue("Final eval should pass: ${finalEval.defectSummary}", finalEval.overallPassed)
        assertEquals("Final eval defects=${finalEval.defectSummary} comps=${finalSession.plan.components.map { "${it.id}:${it.status}:${it.drawnCompleteFrames.size}/${it.allPlannedFrames.size}" }}", DirectorCompletionStatus.ACCEPTED, finalSession.overallStatus)
        assertTrue(finalSession.task.isCompleted)
        assertTrue(finalSession.checkpoints.isNotEmpty())
        assertTrue(finalSession.plan.components.all { it.status == DirectorCompletionStatus.ACCEPTED })
    }
}
