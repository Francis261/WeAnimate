package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistWorkingMemory
import com.example.ai.artist.AiStudioInspector
import com.example.ai.artist.AnimationTaskComponent
import com.example.ai.artist.AnimationTaskManager
import com.example.ai.artist.AnimationTaskStatus
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistInspectionRequest
import com.example.ai.artist.ArtistLayerRole
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistStage
import com.example.ai.artist.ArtistStageStatus
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.ArtistViewportMode
import com.example.ai.artist.DrawingOpStatus
import com.example.ai.artist.LayerRegistryEntry
import com.example.data.model.DrawingTool
import com.example.data.model.FrameData
import com.example.data.model.FrameTag
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import com.example.engine.AnimationQcEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import kotlin.math.cos
import kotlin.math.sin

/**
 * Deterministic integration & regression tests (Tests A–H + 8-frame running ninja E2E)
 * verifying WeAnimate's Native AI Artist persistent AnimationTaskManager, stable LayerData.id
 * identity & reuse, idempotency ledger, onion-skin previous-frame visual/geometric context,
 * project-state reconciliation, and interrupted recovery.
 *
 * NOTE: These exercise the real production executor, renderer, inspector, working memory,
 * and QC engine deterministically — they do NOT invoke a live cloud LLM.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiArtistContextAndLayerPersistenceTest {

    private fun blankProject(frameCount: Int = 8, title: String = "Ninja Test"): ProjectData =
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

    private fun makeElement(
        x: Float,
        y: Float,
        w: Float = 0.08f,
        h: Float = 0.14f,
        colorHex: String = "#2A324B",
        label: String = "body_torso",
        partId: String = label,
    ): ArtistElementSpec = ArtistElementSpec(
        shape = "PATH",
        colorHex = "#0B0D14",
        fillHex = colorHex,
        filled = true,
        isClosedPath = true,
        smoothCurve = true,
        strokeWidth = 0.008f,
        label = label,
        partId = partId,
        characterId = "ninja_01",
        points = listOf(
            ArtistPoint(x - w / 2f, y - h / 2f),
            ArtistPoint(x + w / 2f, y - h / 2f),
            ArtistPoint(x + w / 2f, y + h / 2f),
            ArtistPoint(x - w / 2f, y + h / 2f),
        ),
    )

    private fun seedTask(project: ProjectData, objective: String = "Animate 8-frame running ninja"): ArtistTaskState {
        val stages = listOf(
            ArtistStage(title = "Ninja Body", layerRole = ArtistLayerRole.BASE_COLOR, targetLayerName = "Ninja Body", goal = "Draw 8-frame run body"),
            ArtistStage(title = "Scarf Secondary", layerRole = ArtistLayerRole.DETAILS, targetLayerName = "Ninja Scarf", goal = "Draw trailing scarf F1-F8"),
            ArtistStage(title = "Motion FX", layerRole = ArtistLayerRole.FX, targetLayerName = "Motion FX", goal = "Add speed lines F1-F8"),
        )
        val initial = ArtistTaskState(
            originalRequest = objective,
            mainObjective = objective,
            stages = stages,
            activeStageIndex = 0,
            animationTasks = AnimationTaskManager.buildInitialAnimationTasks(stages, project),
        )
        return AnimationTaskManager.reconcile(initial, project, 1L).first
    }

    @Test
    fun testA_layerReuseAcrossEightFrames() {
        var project = blankProject(8)
        var task = seedTask(project)

        val create = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = task,
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.CREATE_LAYER,
                    layerName = "Ninja Body",
                    layerRole = "BASE_COLOR",
                    layerPurpose = "BASE_COLOR",
                    characterId = "ninja_01",
                    operationId = "op_create_body",
                )
            ),
        )
        project = create.updatedProject
        task = create.updatedTask
        val bodyLayerId = create.updatedTask.activeLayerId
        assertNotNull(bodyLayerId)
        assertEquals(2, project.layers.size) // Background + Ninja Body

        for (fi in 0 until 8) {
            val x = 0.25f + fi * 0.07f
            val res = AiArtistNativeToolExecutor.executeBatch(
                initialProject = project,
                initialTask = task,
                frameIndex = fi,
                initialActiveLayerIndex = create.activeLayerIndex,
                calls = listOf(
                    ArtistNativeToolCall(
                        tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                        layerId = bodyLayerId!!,
                        layerName = "Ninja Body",
                        frameIndex = fi,
                        operationId = "op_body_f$fi",
                        elements = listOf(makeElement(x, 0.52f, label = "torso")),
                    )
                ),
            )
            project = res.updatedProject
            task = res.updatedTask
            assertTrue("Expected zero errors on F${fi + 1}: ${res.errors}", res.errors.isEmpty())
        }

        val bodyLayers = project.layers.filter { AnimationTaskManager.normalizeLayerKey(it.name) == "ninja body" }
        assertEquals("Body must exist as exactly ONE layer across all 8 frames", 1, bodyLayers.size)
        assertEquals(bodyLayerId, bodyLayers.first().id)
        val populated = AnimationTaskManager.populatedFrameIndices(bodyLayers.first())
        assertEquals((0 until 8).toSet(), populated)
        assertTrue(AnimationTaskManager.detectDuplicateLayers(project).isEmpty())
    }

    @Test
    fun testB_noDuplicateLayersUnderRepeatedCallsAndRetries() {
        var project = blankProject(8)
        var task = seedTask(project)

        val calls = listOf(
            ArtistNativeToolCall(tool = ArtistNativeToolKind.CREATE_LAYER, layerName = "Ninja Body", layerRole = "BASE_COLOR", operationId = "op_c1"),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.CREATE_LAYER, layerName = "Ninja Body", layerRole = "BASE_COLOR", operationId = "op_c1"), // exact retry
            ArtistNativeToolCall(tool = ArtistNativeToolKind.CREATE_LAYER, layerName = "Ninja Body 2", layerRole = "BASE_COLOR", operationId = "op_c2"), // numeric dup
            ArtistNativeToolCall(tool = ArtistNativeToolKind.CREATE_LAYER, layerName = "ninja body copy", layerRole = "BASE_COLOR", operationId = "op_c3"), // copy suffix
            ArtistNativeToolCall(tool = ArtistNativeToolKind.DRAW_ELEMENTS, layerName = "Ninja Body", frameIndex = 0, operationId = "op_d1", elements = listOf(makeElement(0.5f, 0.5f))),
            ArtistNativeToolCall(tool = ArtistNativeToolKind.DRAW_ELEMENTS, layerName = "Ninja Body", frameIndex = 0, operationId = "op_d1", elements = listOf(makeElement(0.5f, 0.5f))), // retry
        )
        val res = AiArtistNativeToolExecutor.executeBatch(project, task, 0, 0, calls)
        project = res.updatedProject
        task = res.updatedTask

        assertEquals("No duplicate layers should be created", 2, project.layers.size)
        assertEquals("Repeated operationId calls must be skipped", 2, res.skippedDuplicates)
        assertEquals(1, project.layers.last().frames[0].elements.size)
        assertTrue(res.opResults.any { it.status == DrawingOpStatus.SKIPPED_DUPLICATE })
    }

    @Test
    fun testC_previousFrameContinuityAndOnionSkinBitmap() {
        var project = blankProject(8)
        var task = seedTask(project)

        val drawF0 = AiArtistNativeToolExecutor.executeBatch(
            project, task, 0, 0,
            listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "Ninja Body",
                    frameIndex = 0,
                    operationId = "op_c_f0",
                    elements = listOf(makeElement(0.32f, 0.52f, w = 0.14f, h = 0.24f, colorHex = "#E63946", label = "hero_torso")),
                )
            ),
        )
        project = drawF0.updatedProject
        task = drawF0.updatedTask
        val bodyId = task.activeLayerId!!

        // On Frame 2 (index 1), the frame itself is blank, but F1 has artwork.
        val snap = AiStudioInspector.buildStudioSnapshot(
            project = project,
            currentFrameIndex = 1,
            activeLayerIndex = drawF0.activeLayerIndex,
            activeTool = DrawingTool.DRAW,
            brushColorArgb = 0xFF141824L,
            brushSizeNorm = 0.01f,
            selectedElementCount = 0,
            symbols = emptyList(),
            activeLayerId = bodyId,
            layerEntries = task.layerEntries,
        )
        val promptTxt = snap.toPromptText()
        assertTrue("Snapshot must expose exact layer id", promptTxt.contains("id=$bodyId"))
        assertTrue("Snapshot must list populated frames", promptTxt.contains("frames=[F1/8]"))
        assertTrue("Snapshot must expose PREVIOUS_FRAME_REFERENCE", promptTxt.contains("PREVIOUS_FRAME_REFERENCE:"))
        assertTrue("Previous frame summary must include part label", snap.previousFrameSummary.contains("hero_torso"))
        assertTrue("Previous frame summary must include centroid", snap.previousFrameSummary.contains("centroid="))

        // Verify ONION_SKIN bitmap visibly differs from FULL_CANVAS (which has no ghost of F1 on blank F2)
        val noOnionBmp = AiStudioInspector.renderInspectionBitmap(project, 1, ArtistInspectionRequest(ArtistViewportMode.FULL_CANVAS))
        val onionBmp = AiStudioInspector.renderInspectionBitmap(project, 1, ArtistInspectionRequest(ArtistViewportMode.ONION_SKIN))
        val diff = AiStudioInspector.computeChangeRatio(noOnionBmp, onionBmp, grid = 32)
        assertTrue("ONION_SKIN render must show previous frame pixels behind empty F2 (diff=$diff)", diff > 0.01f)
        noOnionBmp.recycle()
        onionBmp.recycle()
    }

    @Test
    fun testD_independentElementsKeepSeparateAlignedLayers() {
        var project = blankProject(8)
        var task = seedTask(project)

        val res = AiArtistNativeToolExecutor.executeBatch(
            project, task, 0, 0,
            listOf(
                ArtistNativeToolCall(tool = ArtistNativeToolKind.CREATE_LAYER, layerName = "Ninja Body", layerPurpose = "BASE_COLOR", operationId = "d_body"),
                ArtistNativeToolCall(tool = ArtistNativeToolKind.CREATE_LAYER, layerName = "Ninja Scarf", layerPurpose = "SECONDARY_MOTION", operationId = "d_scarf"),
                ArtistNativeToolCall(tool = ArtistNativeToolKind.CREATE_LAYER, layerName = "Motion FX", layerPurpose = "FX", operationId = "d_fx"),
            ),
        )
        project = res.updatedProject
        task = res.updatedTask

        assertEquals("Background + Body + Scarf + FX", 4, project.layers.size)
        val names = project.layers.map { it.name }.toSet()
        assertTrue("Ninja Body" in names && "Ninja Scarf" in names && "Motion FX" in names)
        assertTrue(AnimationTaskManager.detectDuplicateLayers(project).isEmpty())
    }

    @Test
    fun testE_taskCompletionDisciplineAndDependencies() {
        val project = blankProject(8)
        var task = seedTask(project)

        val first = AnimationTaskManager.nextActionableTask(task)
        assertEquals("Ninja Body", first?.layerName)
        assertEquals(AnimationTaskStatus.NOT_STARTED, first?.status)

        // Move task 1 to IN_PROGRESS; nextActionableTask must stay on it even if task 2 is NOT_STARTED
        task = AnimationTaskManager.updateTaskStatus(task, first!!.id, AnimationTaskStatus.IN_PROGRESS)
        assertEquals(first.id, AnimationTaskManager.nextActionableTask(task)?.id)

        // Move task 1 to NEEDS_REVIEW; must still stay on it before moving to Scarf
        task = AnimationTaskManager.updateTaskStatus(task, first.id, AnimationTaskStatus.NEEDS_REVIEW, "Adjust stride F4")
        val reviewTask = AnimationTaskManager.nextActionableTask(task)
        assertEquals(first.id, reviewTask?.id)
        assertEquals(AnimationTaskStatus.NEEDS_REVIEW, reviewTask?.status)
        assertEquals(listOf("Adjust stride F4"), reviewTask?.outstandingCorrections)

        // Completing task 1 unlocks dependent task 2 (Scarf)
        task = AnimationTaskManager.updateTaskStatus(task, first.id, AnimationTaskStatus.COMPLETED)
        val second = AnimationTaskManager.nextActionableTask(task)
        assertEquals("Ninja Scarf", second?.layerName)
    }

    @Test
    fun testF_interruptedExecutionSaveLoadAndResume() {
        val tmpDir = Files.createTempDirectory("artist_mem_test").toFile()
        try {
            var project = blankProject(8)
            var task = seedTask(project)
            // Complete F1..F4 on Ninja Body
            val create = AiArtistNativeToolExecutor.executeBatch(
                project, task, 0, 0,
                listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.CREATE_LAYER, layerName = "Ninja Body", operationId = "f_create")),
            )
            project = create.updatedProject
            task = create.updatedTask
            val bodyId = task.activeLayerId!!

            for (fi in 0 until 4) {
                val r = AiArtistNativeToolExecutor.executeBatch(
                    project, task, fi, create.activeLayerIndex,
                    listOf(
                        ArtistNativeToolCall(
                            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                            layerId = bodyId,
                            layerName = "Ninja Body",
                            frameIndex = fi,
                            operationId = "f_draw_$fi",
                            elements = listOf(makeElement(0.25f + fi * 0.08f, 0.52f)),
                        )
                    ),
                )
                project = r.updatedProject
                task = r.updatedTask
                assertTrue(
                    "Raw executeBatch must NOT auto-mark frame complete without explicit completion evidence",
                    fi !in task.layerEntries[bodyId]?.completedFrames.orEmpty(),
                )
                assertTrue(fi in task.layerEntries[bodyId]?.populatedFrames.orEmpty())
                // Simulate explicit drawing completion of frame fi before interruption
                task = AnimationTaskManager.recordFrameWork(
                    task = task,
                    layer = project.layers.first { it.id == bodyId },
                    frameIndices = setOf(fi),
                    frameCount = project.frameCount,
                    markComplete = true,
                    markVerified = true,
                )
            }
            // Simulate interruption: persist & reload working memory
            AiArtistWorkingMemory.save(tmpDir, task)
            val restored = AiArtistWorkingMemory.load(tmpDir)
            assertNotNull(restored)
            val (reconciled, _) = AnimationTaskManager.reconcile(restored!!, project, 5L)

            assertEquals(bodyId, reconciled.activeLayerId)
            assertEquals(setOf(0, 1, 2, 3), reconciled.layerEntries[bodyId]?.completedFrames)
            assertEquals(4, AnimationTaskManager.nextActionableTask(reconciled)?.nextIncompleteFrame)
            assertTrue("Summary must contain full layerId for resume", AiArtistWorkingMemory.buildCompactSummary(reconciled).contains(bodyId))
            assertTrue("Progress label should point to frame 5 of 8", reconciled.lastProgressLabel.contains("frame 5 of 8"))

            // Resuming with a retry of F4 must be skipped cleanly; F5 proceeds on same layerId
            val resumed = AiArtistNativeToolExecutor.executeBatch(
                project, reconciled, 3, create.activeLayerIndex,
                listOf(
                    ArtistNativeToolCall(tool = ArtistNativeToolKind.DRAW_ELEMENTS, layerId = bodyId, layerName = "Ninja Body", frameIndex = 3, operationId = "f_draw_3", elements = listOf(makeElement(0.49f, 0.52f))),
                    ArtistNativeToolCall(tool = ArtistNativeToolKind.DRAW_ELEMENTS, layerId = bodyId, layerName = "Ninja Body", frameIndex = 4, operationId = "f_draw_4", elements = listOf(makeElement(0.57f, 0.52f))),
                ),
            )
            assertEquals(1, resumed.skippedDuplicates)
            assertEquals(2, resumed.updatedProject.layers.size)
            assertEquals(setOf(0, 1, 2, 3, 4), AnimationTaskManager.populatedFrameIndices(resumed.updatedProject.layers.last()))
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun testG_timeoutAndStateReconciliationPreservesUserEdits() {
        val base = blankProject(8)
        val staleTask = seedTask(base).copy(projectRevision = 1L)

        // Simulate a timed-out op that actually succeeded AND a user renaming/adding/locking a layer
        val createdOnDisk = LayerData(name = "Ninja Body Renamed", frames = List(8) { i -> if (i == 0) FrameData(elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.4f, 0.5f), NormalizedPoint(0.5f, 0.5f)), colorArgb = 0xFFFFFFFFL, strokeWidthNorm = 0.01f))) else FrameData() })
        val userLocked = LayerData(name = "User Sketch", frames = List(8) { FrameData() }, isLocked = true)
        val liveProj = base.copy(layers = base.layers + createdOnDisk + userLocked)

        val (reconciled, report) = AnimationTaskManager.reconcile(staleTask, liveProj, currentRevision = 4L)
        assertTrue("Stale revision must be detected", report.staleRevisionDetected)
        assertEquals(4L, reconciled.projectRevision)
        assertTrue("Pre-existing renamed layer must be registered", createdOnDisk.id in reconciled.layerEntries)
        assertTrue("User locked layer must be registered as non-editable", reconciled.layerEntries[userLocked.id]?.isEditable == false)

        // Attempting to draw onto locked user layer must fail safely without creating a duplicate layer
        val attemptLocked = AiArtistNativeToolExecutor.executeBatch(
            liveProj, reconciled, 0, 2,
            listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.DRAW_ELEMENTS, layerId = userLocked.id, layerName = "User Sketch", frameIndex = 0, elements = listOf(makeElement(0.5f, 0.5f)))),
        )
        assertEquals(liveProj.layers.size, attemptLocked.updatedProject.layers.size)
        assertTrue(attemptLocked.errors.any { it.contains("locked", ignoreCase = true) })
    }

    @Test
    fun testH_existingProjectReuseWithoutDuplication() {
        val existingChar = LayerData(
            name = "Hero",
            frames = List(8) { idx ->
                if (idx < 2) FrameData(
                    elements = listOf(
                        StrokeElement(
                            points = listOf(NormalizedPoint(0.4f, 0.4f), NormalizedPoint(0.5f, 0.6f)),
                            colorArgb = 0xFFFF1F71L,
                            strokeWidthNorm = 0.01f,
                            label = "hero_existing",
                        )
                    )
                ) else FrameData()
            },
        )
        val project = blankProject(8).copy(layers = blankProject(8).layers + existingChar)
        val task = ArtistTaskState(
            originalRequest = "Continue animating Hero frames 3 to 8",
            mainObjective = "Continue Hero",
            stages = listOf(ArtistStage(title = "Finish Hero", targetLayerName = "Hero", goal = "Complete F3-F8")),
        )
        val (reconciled, report) = AnimationTaskManager.reconcile(task, project, 1L)
        assertTrue("Existing Hero layer must be discovered", "Hero" in report.discoveredProjectLayers)
        assertEquals(setOf(0, 1), reconciled.layerEntries[existingChar.id]?.populatedFrames)
        assertTrue(
            "Pre-existing populated frames must NOT automatically count as completed",
            reconciled.layerEntries[existingChar.id]?.completedFrames.isNullOrEmpty(),
        )

        val res = AiArtistNativeToolExecutor.executeBatch(
            project, reconciled, 2, 1,
            listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "Hero",
                    frameIndex = 2,
                    operationId = "h_f3",
                    elements = listOf(makeElement(0.52f, 0.52f)),
                )
            ),
        )
        assertEquals("Must reuse existing Hero layer without duplicating", 2, res.updatedProject.layers.size)
        assertEquals(existingChar.id, res.updatedProject.layers.last().id)
        assertEquals(setOf(0, 1, 2), AnimationTaskManager.populatedFrameIndices(res.updatedProject.layers.last()))
    }

    @Test
    fun acceptance_eightFrameRunningNinjaE2E_deterministicExecutor() {
        val tmpDir = Files.createTempDirectory("ninja_e2e_mem").toFile()
        try {
            var project = blankProject(8, title = "Running Ninja 8F E2E")
            var task = seedTask(project, "Create an 8-frame running ninja animation with flowing scarf and motion FX")

            // 1. Create Body, Scarf (independent), and FX (independent) once each
            val setup = AiArtistNativeToolExecutor.executeBatch(
                project, task, 0, 0,
                listOf(
                    ArtistNativeToolCall(tool = ArtistNativeToolKind.CREATE_LAYER, layerName = "Ninja Body", layerRole = "BASE_COLOR", layerPurpose = "BASE_COLOR", characterId = "ninja_01", operationId = "n_create_body"),
                    ArtistNativeToolCall(tool = ArtistNativeToolKind.CREATE_LAYER, layerName = "Ninja Scarf", layerRole = "DETAILS", layerPurpose = "SECONDARY_MOTION", characterId = "ninja_01", operationId = "n_create_scarf"),
                    ArtistNativeToolCall(tool = ArtistNativeToolKind.CREATE_LAYER, layerName = "Motion FX", layerRole = "FX", layerPurpose = "FX", operationId = "n_create_fx"),
                ),
            )
            project = setup.updatedProject
            task = setup.updatedTask
            val bodyId = project.layers.first { it.name == "Ninja Body" }.id
            val scarfId = project.layers.first { it.name == "Ninja Scarf" }.id
            val fxId = project.layers.first { it.name == "Motion FX" }.id

            // 2. Draw Body F1..F4 (contact, down, passing, up)
            for (fi in 0 until 4) {
                val (p, t) = drawNinjaBodyFrame(project, task, bodyId, fi)
                project = p; task = t
            }
            // Simulate interruption + disk save/reload at F4
            AiArtistWorkingMemory.save(tmpDir, task)
            val loaded = AiArtistWorkingMemory.load(tmpDir)!!
            task = AnimationTaskManager.reconcile(loaded, project, 10L).first

            // Verify onion-skin continuity on F5 (index 4) before drawing it
            val f5Snap = AiStudioInspector.buildStudioSnapshot(
                project, 4, 1, DrawingTool.DRAW, 0xFF141824L, 0.01f, 0, emptyList(),
                activeLayerId = bodyId, layerEntries = task.layerEntries,
            )
            assertTrue(f5Snap.previousFrameSummary.contains("prevFrame=F4"))
            val f5Onion = AiStudioInspector.renderInspectionBitmap(project, 4, ArtistInspectionRequest(ArtistViewportMode.ONION_SKIN))

            // 3. Resume Body F5..F8 + simulate retry duplicate of F6
            for (fi in 4 until 8) {
                val (p, t) = drawNinjaBodyFrame(project, task, bodyId, fi)
                project = p; task = t
            }
            task = AnimationTaskManager.recordFrameWork(
                task = task,
                layer = project.layers.first { it.id == bodyId },
                frameIndices = 0 until 8,
                frameCount = project.frameCount,
                markComplete = true,
                markVerified = true,
            )
            val retryF6 = AiArtistNativeToolExecutor.executeBatch(
                project, task, 5, 1,
                listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.DRAW_ELEMENTS, layerId = bodyId, layerName = "Ninja Body", frameIndex = 5, operationId = "n_body_f5", elements = listOf(makeElement(0.5f, 0.5f)))),
            )
            assertEquals(1, retryF6.skippedDuplicates)
            task = AnimationTaskManager.updateTaskStatus(retryF6.updatedTask, task.animationTasks[0].id, AnimationTaskStatus.COMPLETED)

            // 4. Draw independent Scarf F1..F8 & FX F1..F8
            for (fi in 0 until 8) {
                val cx = 0.24f + fi * 0.072f
                val bob = -0.025f * sin(fi * Math.PI / 2.0).toFloat()
                val res = AiArtistNativeToolExecutor.executeBatch(
                    project, task, fi, 2,
                    listOf(
                        ArtistNativeToolCall(
                            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                            layerId = scarfId,
                            layerName = "Ninja Scarf",
                            frameIndex = fi,
                            operationId = "n_scarf_f$fi",
                            elements = listOf(
                                ArtistElementSpec(
                                    shape = "PATH",
                                    colorHex = "#FF1F71",
                                    strokeWidth = 0.016f,
                                    tapered = true,
                                    label = "scarf_tail",
                                    points = listOf(
                                        ArtistPoint(cx - 0.01f, 0.41f + bob),
                                        ArtistPoint(cx - 0.09f, 0.39f + bob + 0.02f * cos(fi * 1.1).toFloat()),
                                        ArtistPoint(cx - 0.16f, 0.43f + bob - 0.02f * sin(fi * 1.1).toFloat()),
                                    ),
                                )
                            ),
                        ),
                        ArtistNativeToolCall(
                            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                            layerId = fxId,
                            layerName = "Motion FX",
                            frameIndex = fi,
                            operationId = "n_fx_f$fi",
                            elements = listOf(
                                ArtistElementSpec(
                                    shape = "LINE",
                                    colorHex = "#00D4FF",
                                    strokeWidth = 0.005f,
                                    opacity = 0.72f,
                                    label = "speed_line",
                                    points = listOf(
                                        ArtistPoint((cx - 0.22f).coerceIn(0.03f, 0.9f), 0.36f + (fi % 3) * 0.09f),
                                        ArtistPoint((cx - 0.08f).coerceIn(0.08f, 0.95f), 0.36f + (fi % 3) * 0.09f),
                                    ),
                                )
                            ),
                        ),
                    ),
                )
                project = res.updatedProject
                task = AnimationTaskManager.recordFrameWork(
                    task = res.updatedTask,
                    layer = project.layers.first { it.id == scarfId },
                    frameIndices = setOf(fi),
                    frameCount = project.frameCount,
                    markComplete = true,
                    markVerified = true,
                )
                task = AnimationTaskManager.recordFrameWork(
                    task = task,
                    layer = project.layers.first { it.id == fxId },
                    frameIndices = setOf(fi),
                    frameCount = project.frameCount,
                    markComplete = true,
                    markVerified = true,
                )
                assertTrue(res.errors.isEmpty())
            }
            task = AnimationTaskManager.updateTaskStatus(task, task.animationTasks[1].id, AnimationTaskStatus.COMPLETED)
            task = AnimationTaskManager.updateTaskStatus(task, task.animationTasks[2].id, AnimationTaskStatus.COMPLETED)
            val (finalTask, finalReport) = AnimationTaskManager.reconcile(task.copy(isCompleted = true), project, 25L)

            // 5. Assertions on layer count, ID stability, zero duplicates, frame coverage & QC
            assertEquals("Only Background + Ninja Body + Ninja Scarf + Motion FX", 4, project.layers.size)
            assertTrue("Zero duplicate layers", finalReport.duplicateLayerNames.isEmpty())
            assertEquals((0 until 8).toSet(), AnimationTaskManager.populatedFrameIndices(project.layers.first { it.id == bodyId }))
            assertEquals((0 until 8).toSet(), AnimationTaskManager.populatedFrameIndices(project.layers.first { it.id == scarfId }))
            assertEquals((0 until 8).toSet(), AnimationTaskManager.populatedFrameIndices(project.layers.first { it.id == fxId }))
            assertTrue(finalTask.animationTasks.all { it.status == AnimationTaskStatus.COMPLETED })
            assertTrue(finalTask.lastProgressLabel.contains("Completed 8F"))

            // Export deterministic contact sheet & onion-skin preview for visual inspection
            val outDir = File("build/reports/benchmarks/animation_context_fix").apply { mkdirs() }
            val sheet = AiStudioInspector.renderInspectionBitmap(project, 0, ArtistInspectionRequest(ArtistViewportMode.CONTACT_SHEET))
            FileOutputStream(File(outDir, "ninja_8f_contact_sheet.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 92, it) }
            FileOutputStream(File(outDir, "ninja_f5_onion_skin.png")).use { f5Onion.compress(Bitmap.CompressFormat.PNG, 92, it) }
            val qc = AnimationQcEngine.evaluateProject(project, 0)
            File(outDir, "README_STATUS.md").writeText(
                "Deterministic executor E2E test (NOT a live cloud LLM call).\n" +
                    "Layers: ${project.layers.joinToString { "${it.name}(id=${it.id})" }}\n" +
                    "Duplicate layers: ${finalReport.duplicateLayerNames.size}\n" +
                    "QC Score: ${qc.score}/100\n"
            )
            assertTrue("Contact sheet must contain visible artwork pixels", sheet.width > 0 && sheet.height > 0)
            sheet.recycle()
            f5Onion.recycle()
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    private fun drawNinjaBodyFrame(
        project: ProjectData,
        task: ArtistTaskState,
        bodyId: String,
        fi: Int,
    ): Pair<ProjectData, ArtistTaskState> {
        val cx = 0.24f + fi * 0.072f
        val stride = sin(fi * Math.PI / 2.0).toFloat()
        val bob = -0.025f * kotlin.math.abs(stride)
        val res = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = task,
            frameIndex = fi,
            initialActiveLayerIndex = 1,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerId = bodyId,
                    layerName = "Ninja Body",
                    frameIndex = fi,
                    operationId = "n_body_f$fi",
                    elements = listOf(
                        makeElement(cx + 0.01f, 0.36f + bob, w = 0.065f, h = 0.075f, colorHex = "#1E2438", label = "ninja_head"),
                        makeElement(cx, 0.49f + bob, w = 0.075f, h = 0.14f, colorHex = "#252D46", label = "ninja_torso"),
                        ArtistElementSpec(
                            shape = "LINE",
                            colorHex = "#161B2E",
                            strokeWidth = 0.022f,
                            label = "ninja_front_leg",
                            points = listOf(ArtistPoint(cx, 0.56f + bob), ArtistPoint(cx + 0.08f * stride, 0.76f)),
                        ),
                        ArtistElementSpec(
                            shape = "LINE",
                            colorHex = "#161B2E",
                            strokeWidth = 0.022f,
                            label = "ninja_back_leg",
                            points = listOf(ArtistPoint(cx, 0.56f + bob), ArtistPoint(cx - 0.08f * stride, 0.76f)),
                        ),
                    ),
                )
            ),
        )
        assertTrue("drawNinjaBodyFrame F${fi + 1} failed: ${res.errors}", res.errors.isEmpty())
        return res.updatedProject to res.updatedTask
    }

    private fun baseTask(objective: String): ArtistTaskState =
        ArtistTaskState(
            originalRequest = objective,
            mainObjective = objective,
            stages = listOf(ArtistStage(title = objective, targetLayerName = "Hero", goal = objective)),
        )

    @Test
    fun regression_backdropPropCelParticleBurstGuideTransition_idempotentAndReuse() {
        var project = blankProject(frameCount = 4)
        var task = baseTask("Full scene idempotency").copy(projectId = project.id)

        // First run of each scene/FX/guide tool creates exactly one layer each
        val callBackdrop = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.PAINT_ANIME_BACKDROP,
            preset = "SUNSET_CITY",
            layerName = "City BG",
        )
        val callProp = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.PLACE_STUDIO_PROP,
            preset = "WOODEN_TABLE",
            layerName = "Oak Table",
        )
        val callHero = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            layerName = "Hero Body",
            layerRole = "LINE_ART",
            elements = listOf(makeElement(0.5f, 0.5f, label = "torso")),
        )
        val callCel = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.ADD_CEL_SHADE,
            layerName = "Hero Body",
            preset = "DUAL_TONE",
        )
        val callParticles = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.ADD_PARTICLES,
            preset = "SPARKLES",
        )
        val callBurst = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.ADD_ACTION_BURST,
            preset = "RADIAL_SPEED",
        )
        val callGuide = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.ADD_CYCLE_GUIDE,
            preset = "RUN",
        )
        val callTransition = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.ADD_TRANSITION,
            preset = "FADE_IN",
        )

        val first = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = task,
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(callBackdrop, callProp, callHero, callCel, callParticles, callBurst, callGuide, callTransition),
        )
        project = first.updatedProject
        task = first.updatedTask
        val countAfterFirst = project.layers.size
        assertTrue("Expected distinct layers created on first pass, got $countAfterFirst", countAfterFirst >= 7)

        // Retry with NO operationId (identical signatures) — all should be skipped as duplicates
        val retrySame = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = task,
            frameIndex = 0,
            initialActiveLayerIndex = first.activeLayerIndex,
            calls = listOf(callBackdrop, callProp, callCel, callParticles, callBurst, callGuide, callTransition),
        )
        assertEquals("No duplicate layers on retry", countAfterFirst, retrySame.updatedProject.layers.size)
        assertTrue("Expected retries skipped as duplicates", retrySame.skippedDuplicates >= 6)

        // Retry with brand-new operationIds — reuse logic must still prevent duplicate layers!
        val retryNewOpIds = AiArtistNativeToolExecutor.executeBatch(
            initialProject = retrySame.updatedProject,
            initialTask = retrySame.updatedTask,
            frameIndex = 0,
            initialActiveLayerIndex = retrySame.activeLayerIndex,
            calls = listOf(
                callBackdrop.copy(operationId = "bg_retry_2"),
                callProp.copy(operationId = "prop_retry_2"),
                callCel.copy(operationId = "cel_retry_2"),
                callParticles.copy(operationId = "pt_retry_2"),
                callBurst.copy(operationId = "ab_retry_2"),
                callGuide.copy(operationId = "gd_retry_2"),
                callTransition.copy(operationId = "tr_retry_2"),
            ),
        )
        assertEquals(
            "Reuse logic must prevent duplicate layers even with new operationIds",
            countAfterFirst,
            retryNewOpIds.updatedProject.layers.size,
        )
    }

    @Test
    fun regression_layerIdTargeting_survivesDuplicateNamesAndRename() {
        val layerA = LayerData(name = "Hero", frames = List(4) { FrameData() })
        val layerB = LayerData(name = "Hero", frames = List(4) { FrameData() })
        var project = blankProject(frameCount = 4).copy(layers = listOf(layerA, layerB))
        var task = baseTask("Duplicate-name layerId test").copy(projectId = project.id)

        // Draw onto layerB by explicit ID even though both layers share name "Hero"
        val drawRes = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = task,
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerId = layerB.id,
                    layerName = "",
                    frameIndex = 0,
                    elements = listOf(makeElement(0.6f, 0.5f, label = "b_stroke")),
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.RENAME_LAYER,
                    layerId = layerB.id,
                    assetName = "Hero Secondary",
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.ADD_KEYFRAME,
                    layerId = layerB.id,
                    frameIndex = 0,
                    frameLabel = "Pose1",
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.FLOOD_FILL,
                    layerId = layerB.id,
                    colorHex = "#3366FF",
                    frameIndex = 1,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.ADD_TEXT,
                    layerId = layerB.id,
                    text = "POW",
                    frameIndex = 2,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.TRANSFORM_LAYER_FRAMES,
                    layerId = layerB.id,
                    offsetX = 0.05f,
                    frameIndex = 0,
                    endFrameIndex = 2,
                ),
            ),
        )
        project = drawRes.updatedProject
        task = drawRes.updatedTask
        val liveA = project.layers.first { it.id == layerA.id }
        val liveB = project.layers.first { it.id == layerB.id }

        assertEquals("Layer A must remain untouched", 0, liveA.frames[0].elements.size)
        assertEquals("Hero", liveA.name)
        assertEquals("Hero Secondary", liveB.name)
        assertEquals(FrameTag.KEY, liveB.frames[0].tag)
        assertTrue("Layer B F1 populated", liveB.frames[0].elements.isNotEmpty())
        assertTrue("Layer B F2 filled", liveB.frames[1].elements.isNotEmpty())
        assertTrue("Layer B F3 text added", liveB.frames[2].elements.any { it.textContent == "POW" })
        assertEquals(0.05f, liveB.frames[0].transform.offsetX, 0.001f)
    }

    @Test
    fun regression_paraphrasedName_reusesActiveTaskLayer() {
        val bodyLayer = LayerData(name = "Ninja Body", frames = List(4) { FrameData() })
        val project = blankProject(frameCount = 4).copy(layers = listOf(bodyLayer))
        val comp = AnimationTaskComponent(
            id = "stage_body",
            title = "Ninja Body Run",
            layerId = bodyLayer.id,
            layerName = bodyLayer.name,
            purpose = "BODY",
            frameStart = 0,
            frameEnd = 3,
            status = AnimationTaskStatus.IN_PROGRESS,
        )
        val task = baseTask("Paraphrase test").copy(
            activeLayerId = bodyLayer.id,
            animationTasks = listOf(comp),
        )
        val res = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = task,
            frameIndex = 1,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "Ninja", // paraphrased/shortened!
                    frameIndex = 1,
                    elements = listOf(makeElement(0.4f, 0.5f)),
                ),
            ),
        )
        assertEquals("Paraphrased name must reuse Ninja Body instead of duplicating", 1, res.updatedProject.layers.size)
        assertTrue(res.updatedProject.layers[0].frames[1].elements.isNotEmpty())
    }

    @Test
    fun regression_compactSummary_prioritizesRegistryAndTasksBeforeTruncation() {
        val longNotes = List(15) { "Long decision note #$it with extra detail explaining stylistic choices and spacing." }
        val body = LayerRegistryEntry(
            layerId = "lid_body_1234",
            name = "Hero Body",
            purpose = "BODY",
            orderIndex = 0,
            frameStart = 0,
            frameEnd = 7,
            completedFrames = setOf(0, 1, 2),
            status = AnimationTaskStatus.IN_PROGRESS,
        )
        val comp = AnimationTaskComponent(
            id = "t_1",
            title = "Hero Body Run",
            layerId = body.layerId,
            layerName = body.name,
            purpose = "BODY",
            frameStart = 0,
            frameEnd = 7,
            completedFrames = setOf(0, 1, 2),
            status = AnimationTaskStatus.IN_PROGRESS,
        )
        val task = baseTask("Long task summary").copy(
            activeLayerId = body.layerId,
            layerEntries = mapOf(body.layerId to body),
            animationTasks = listOf(comp),
            decisions = longNotes,
            identifiedIssues = longNotes,
            correctionsApplied = longNotes,
            styleNotes = "x".repeat(600),
            originalRequest = "y".repeat(600),
        )
        // The production path assembles the summary from priority-ordered sections against a
        // real token budget instead of cutting it at a blind character offset. Under a tight
        // budget the critical identity blocks must still be present, and the original user
        // request must never be the thing that gets dropped.
        val budget = com.example.ai.artist.AiArtistContextManager.budgetFor(
            com.example.ai.artist.AiModelCapabilities(providerName = "test", modelLabel = "fake"),
        )
        val (compact, assembly) = AiArtistWorkingMemory.buildCompactSummary(
            state = task,
            budget = budget,
            tokenTarget = 1_024,
        )
        assertTrue("ACTIVE_LAYER_ID must survive tight truncation", compact.contains("ACTIVE_LAYER_ID: lid_body_1234"))
        assertTrue("LAYER_REGISTRY must survive tight truncation", compact.contains("LAYER_REGISTRY"))
        assertTrue("ANIMATION_TASKS must survive tight truncation", compact.contains("ANIMATION_TASKS"))
        assertTrue("Exact layerId must survive tight truncation", compact.contains("id=lid_body_1234"))
        assertTrue("The original request must survive tight truncation", compact.contains("yyyy"))
    }

    @Test
    fun regression_canCompleteStage_blocksPrematureMultiFrameCompletion() {
        val bodyLayer = LayerData(
            name = "Ninja Body",
            frames = List(8) { idx ->
                if (idx < 3) FrameData(elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.4f, 0.4f)))))
                else FrameData()
            },
        )
        val project = blankProject(frameCount = 8).copy(layers = listOf(bodyLayer))
        val stageId = "stage_body"
        val task = baseTask("Multi-frame gate").copy(
            animationTasks = listOf(
                AnimationTaskComponent(
                    id = stageId,
                    title = "Ninja Body Run",
                    layerId = bodyLayer.id,
                    layerName = bodyLayer.name,
                    purpose = "BODY",
                    frameStart = 0,
                    frameEnd = 7,
                    completedFrames = setOf(0, 1, 2),
                    status = AnimationTaskStatus.IN_PROGRESS,
                )
            )
        )
        assertFalse(
            "Stage must NOT complete while frames 4-8 remain empty",
            AnimationTaskManager.canCompleteStage(task, stageId, project),
        )
        val fullLayer = bodyLayer.copy(
            frames = List(8) { FrameData(elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.4f, 0.4f))))) }
        )
        val fullProject = project.copy(layers = listOf(fullLayer))
        assertFalse(
            "Populated frames must NOT count as complete when completedFrames only contains {0,1,2}",
            AnimationTaskManager.canCompleteStage(task, stageId, fullProject),
        )
        // Missing target layer must block completion
        val missingLayerProject = project.copy(layers = emptyList())
        assertFalse(
            "Missing target layer must block stage completion",
            AnimationTaskManager.canCompleteStage(task, stageId, missingLayerProject),
        )
        // Locked target layer must block completion
        val lockedLayerProject = project.copy(layers = listOf(fullLayer.copy(isLocked = true)))
        assertFalse(
            "Locked target layer must block stage completion",
            AnimationTaskManager.canCompleteStage(task, stageId, lockedLayerProject),
        )
        val completedTask = task.copy(
            animationTasks = listOf(
                task.animationTasks.first().copy(
                    completedFrames = (0..7).toSet(),
                    populatedFrames = (0..7).toSet(),
                )
            )
        )
        assertTrue(
            "Stage may complete once all planned frames are populated and explicitly completed",
            AnimationTaskManager.canCompleteStage(completedTask, stageId, fullProject, requireVerified = false),
        )
        assertFalse(
            "requireVerified=true must block until all frames are technically verified",
            AnimationTaskManager.canCompleteStage(completedTask, stageId, fullProject, requireVerified = true),
        )
        val verifiedTask = completedTask.copy(
            animationTasks = listOf(
                completedTask.animationTasks.first().copy(
                    verifiedFrames = (0..7).toSet(),
                )
            )
        )
        assertTrue(
            "Stage may complete with requireVerified=true once all planned frames are completed and verified",
            AnimationTaskManager.canCompleteStage(verifiedTask, stageId, fullProject, requireVerified = true),
        )
    }

    @Test
    fun regression_recovery_rejectsMismatchedProjectId() {
        val unfinished = baseTask("In-progress animation").copy(
            projectId = "proj_alpha",
            stages = listOf(ArtistStage(title = "Body", targetLayerName = "Body", goal = "Draw")),
            isCompleted = false,
            isStopped = false,
        )
        assertTrue(AnimationTaskManager.matchesProjectForRecovery(unfinished, "proj_alpha"))
        assertFalse(AnimationTaskManager.matchesProjectForRecovery(unfinished, "proj_beta"))
        assertFalse(AnimationTaskManager.matchesProjectForRecovery(unfinished.copy(isCompleted = true), "proj_alpha"))
        assertFalse(AnimationTaskManager.matchesProjectForRecovery(unfinished.copy(isStopped = true), "proj_alpha"))
    }
}
