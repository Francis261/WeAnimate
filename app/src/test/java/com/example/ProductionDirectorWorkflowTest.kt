package com.example

import android.app.Application
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.ai.artist.AiModelCapabilities
import com.example.ai.artist.AiArtistProvider
import com.example.ai.artist.AiArtistRunMode
import com.example.ai.artist.AiArtistWorkingMemory
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistLayerRole
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPlanResponse
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistStage
import com.example.ai.artist.ArtistStepResponse
import com.example.ai.artist.ArtistStageStatus
import com.example.ai.artist.director.AiAnimationDirector
import com.example.ai.artist.director.AiRecoveryManager
import com.example.ai.artist.director.AiVisualContextEngine
import com.example.ai.artist.director.DirectorCompletionStatus
import com.example.ai.artist.director.FrameCompletionState
import com.example.ai.artist.director.VisionInspectionFinding
import com.example.ai.artist.director.VisionInspectionRecord
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import com.example.viewmodel.AiArtistRuntime
import com.example.viewmodel.EditorUiState
import com.example.viewmodel.EditorViewModel
import com.example.viewmodel.startAutonomousAiArtist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * TRUE PRODUCTION-PATH integration tests for the AI Animation Director.
 *
 * Unlike isolated unit tests that invoke `AiAnimationDirector.executeDirectedStep()` directly,
 * these tests drive the REAL in-app production orchestrator (`EditorViewModel.startAutonomousAiArtist`
 * -> `runArtistExecutionLoop` -> `prepareArtistStepContext` -> `provider.executeArtistStep`
 * -> `executeExpandedArtistCalls` -> `AiAnimationDirector.executeDirectedStep`
 * -> `AiArtistNativeToolExecutor.executeBatch` -> `applyPostArtistExecState`
 * -> `evaluateAndRecordArtistStepOutcome` -> `runVisualReviewAndAdvance`).
 *
 * NOTE: Uses a deterministic fake [AiArtistProvider] because live cloud LLM API keys are not
 * configured in this container. This proves production wiring and deterministic guarantees —
 * it is NOT a live cloud LLM test.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProductionDirectorWorkflowTest {

    private lateinit var app: Application
    private lateinit var vm: EditorViewModel

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        AiArtistRuntime.directorStepsExecuted = 0
        AiArtistRuntime.visualImagesAttachedCount = 0
        AiArtistRuntime.visualUploadsSkippedCount = 0
        AiArtistRuntime.nonVisionFallbacksCount = 0
        AiArtistRuntime.postDrawingVisionReviewsCount = 0
        AiArtistRuntime.lastVisualReviewSource = "UNREVIEWED"
        AiArtistRuntime.activeDirectorSession = null
        AiArtistRuntime.transactions.clear()
        AiArtistRuntime.checkpoints.clear()
        val memDir = File(app.filesDir, "ai_artist_memory")
        AiArtistWorkingMemory.clear(memDir)
        AiRecoveryManager.clearPlan(memDir)
        AiRecoveryManager.clearCheckpoints(memDir)
        AiVisualContextEngine.clearCache()
        vm = EditorViewModel(app)
    }

    @After
    fun tearDown() {
        AiArtistRuntime.activeJob?.cancel()
        AiArtistRuntime.activeJob = null
        AiVisualContextEngine.clearCache()
    }

    private fun testCapabilities(supportsVision: Boolean) = AiModelCapabilities(
        providerName = "DeterministicTest",
        modelLabel = "Test-Dir-v1",
        supportsVision = supportsVision,
        supportsToolCalling = true,
        supportsDirectImageGen = false,
    )

    private fun heroStrokeSpecs(cx: Float = 0.50f, cy: Float = 0.50f, label: String = "Hero"): List<ArtistElementSpec> = listOf(
        ArtistElementSpec(
            points = listOf(ArtistPoint(cx, cy - 0.12f), ArtistPoint(cx, cy + 0.12f)),
            colorHex = "#EF4444",
            strokeWidth = 0.012f,
            brushStyle = "INK",
            label = "$label Torso",
        ),
        ArtistElementSpec(
            points = listOf(ArtistPoint(cx - 0.08f, cy), ArtistPoint(cx + 0.08f, cy)),
            colorHex = "#EF4444",
            strokeWidth = 0.010f,
            brushStyle = "INK",
            label = "$label Arms",
        ),
        ArtistElementSpec(
            points = listOf(ArtistPoint(cx - 0.05f, cy + 0.12f), ArtistPoint(cx + 0.05f, cy + 0.24f)),
            colorHex = "#1E293B",
            strokeWidth = 0.010f,
            brushStyle = "INK",
            label = "$label Legs",
        ),
        ArtistElementSpec(
            points = listOf(ArtistPoint(cx - 0.03f, cy - 0.18f), ArtistPoint(cx + 0.03f, cy - 0.12f)),
            shape = "OVAL",
            filled = true,
            colorHex = "#FDE68A",
            label = "$label Head",
        ),
        ArtistElementSpec(
            points = listOf(ArtistPoint(cx - 0.04f, cy - 0.20f), ArtistPoint(cx + 0.04f, cy - 0.16f)),
            colorHex = "#1B1E28",
            strokeWidth = 0.009f,
            label = "$label Hair",
        ),
        ArtistElementSpec(
            points = listOf(ArtistPoint(cx + 0.03f, cy - 0.08f), ArtistPoint(cx + 0.14f, cy - 0.02f)),
            colorHex = "#DC2626",
            strokeWidth = 0.008f,
            label = "$label Scarf",
        ),
    )

    @Test
    fun visualContextDelivery_visionVsNonVision_andDeduplicatesUnchangedFrame() {
        val project = ProjectData(
            id = "proj_vctx",
            title = "VCtx Test",
            frameCount = 4,
            fps = 12,
            layers = listOf(
                LayerData(
                    id = "hero_layer",
                    name = "Hero",
                    frames = listOf(
                        FrameData(elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.4f, 0.5f), NormalizedPoint(0.5f, 0.6f))))),
                        FrameData(elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.45f, 0.5f), NormalizedPoint(0.55f, 0.6f))))),
                        FrameData(),
                        FrameData(),
                    ),
                )
            ),
        )

        // 1. Vision provider on F2 receives REAL onion-skin adjacent-frame bitmap
        val f2Vision = AiVisualContextEngine.buildProviderVisualContext(
            project = project,
            frameIndex = 1,
            projectRevision = 1L,
            targetLayerId = "hero_layer",
            requestedMode = com.example.ai.artist.ArtistViewportMode.FULL_CANVAS,
            supportsVision = true,
            lastSentSignature = null,
        )
        assertTrue("Expected real bitmap attached for vision model on F2", f2Vision.wasImageAttached)
        assertNotNull(f2Vision.bitmap)
        // The attached image must be the REAL composition the model produced. It used to be
        // swapped for an onion-skin render on every frame > 0, which meant the model never
        // saw its own output and could not judge it.
        assertEquals(com.example.ai.artist.ArtistViewportMode.FULL_CANVAS, f2Vision.mode)
        assertTrue(f2Vision.structuredGeometrySummary.contains("prevF=1"))

        // Onion skin is still delivered when it is explicitly requested.
        val f2Onion = AiVisualContextEngine.buildProviderVisualContext(
            project = project,
            frameIndex = 1,
            projectRevision = 1L,
            targetLayerId = "hero_layer",
            requestedMode = com.example.ai.artist.ArtistViewportMode.ONION_SKIN,
            supportsVision = true,
            lastSentSignature = null,
        )
        assertEquals(com.example.ai.artist.ArtistViewportMode.ONION_SKIN, f2Onion.mode)
        assertTrue("Expected an onion-skin bitmap when explicitly requested", f2Onion.wasImageAttached)

        // 2. Same unchanged frame & revision skips redundant upload
        val f2Dup = AiVisualContextEngine.buildProviderVisualContext(
            project = project,
            frameIndex = 1,
            projectRevision = 1L,
            targetLayerId = "hero_layer",
            requestedMode = com.example.ai.artist.ArtistViewportMode.FULL_CANVAS,
            supportsVision = true,
            lastSentSignature = f2Vision.visualSignature,
        )
        assertFalse(f2Dup.wasImageAttached)
        assertTrue("Expected duplicate unchanged upload to be skipped", f2Dup.skippedUnchangedUpload)
        assertNull(f2Dup.bitmap)

        // 3. Non-vision model receives null bitmap + structured geometry fallback (never claims image sent!)
        val f2TextOnly = AiVisualContextEngine.buildProviderVisualContext(
            project = project,
            frameIndex = 1,
            projectRevision = 1L,
            targetLayerId = "hero_layer",
            requestedMode = com.example.ai.artist.ArtistViewportMode.FULL_CANVAS,
            supportsVision = false,
            lastSentSignature = null,
        )
        assertFalse(f2TextOnly.wasImageAttached)
        assertNull(f2TextOnly.bitmap)
        assertTrue(f2TextOnly.structuredGeometrySummary.contains("Non-vision model"))
        assertTrue(f2TextOnly.structuredGeometrySummary.contains("prevF=1"))
    }

    @Test
    fun frameCompletionSemantics_partialFrameCannotBeAutoAccepted_andStaleRevisionBlocked() {
        val memDir = File(app.filesDir, "ai_artist_memory_sem")
        memDir.mkdirs()
        try {
            val baseProj = ProjectData(
                id = "proj_sem",
                title = "Semantics Test",
                frameCount = 2,
                fps = 12,
                layers = listOf(LayerData(id = "user_bg", name = "Background", isBackgroundFill = true, frames = List(2) { FrameData() })),
            )
            var (session, proj) = AiAnimationDirector.initializeSession(
                userRequest = "2 frame waving hero",
                project = baseProj,
                projectRevision = 1L,
                memoryDir = memDir,
            )
            var rev = 1L
            // Draw ONE rough stroke on F1 & F2 WITHOUT marking frame drawing complete
            for (fi in 0..1) {
                val res = AiAnimationDirector.executeDirectedStep(
                    session = session,
                    project = proj,
                    liveRevision = rev,
                    toolCalls = listOf(
                        ArtistNativeToolCall(
                            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                            frameIndex = fi,
                            operationId = "partial_f$fi",
                            elements = heroStrokeSpecs(0.5f, 0.5f),
                        )
                    ),
                    memoryDir = memDir,
                    markFrameDrawingComplete = false,
                )
                session = res.session
                proj = res.project
                rev = session.task.projectRevision
            }
            // Frames have content, YET must NOT be promoted to TECHNICALLY_COMPLETE or ACCEPTED!
            val bodyComp = session.plan.components.first { it.id == "comp_body" }
            assertEquals("Populated frames tracked accurately", setOf(0, 1), bodyComp.populatedFrames)
            assertTrue("Partially drawn frames must NOT be marked drawnComplete", bodyComp.drawnCompleteFrames.isEmpty())
            assertEquals(DirectorCompletionStatus.IN_PROGRESS, bodyComp.status)

            val (afterReview, _) = AiAnimationDirector.runVisualReviewAndAdvance(
                session = session,
                project = proj,
                liveRevision = rev,
                memoryDir = memDir,
            )
            assertFalse("Partial frames must NEVER be accepted", afterReview.overallStatus == DirectorCompletionStatus.ACCEPTED)
            assertFalse(afterReview.task.isCompleted)

            // Even if frames ARE marked drawn complete, a STALE quality evaluation revision must be rejected!
            val marked = AiAnimationDirector.markComponentFramesComplete(afterReview, bodyComp.id, setOf(0, 1), proj)
            val (staleRes, staleEval) = AiAnimationDirector.runVisualReviewAndAdvance(
                session = marked,
                project = proj,
                liveRevision = rev + 5L,
                expectedDocumentRevision = rev,
                memoryDir = memDir,
            )
            assertEquals("STALE_QUALITY_RESULT", staleRes.lastError?.code)
            assertEquals(DirectorCompletionStatus.NEEDS_REVIEW, staleEval.status)
            assertFalse(staleRes.task.isCompleted)
        } finally {
            memDir.deleteRecursively()
        }
    }

    @Test
    fun productionWorkflow_routesThroughDirectorExecuteDirectedStep_deliversVision_preventsDup_andPreservesUserArt() = runTest {
        // Seed a real project with a user-authored layer
        val userLayer = LayerData(
            id = "user_prop",
            name = "User Marker",
            frames = List(2) {
                FrameData(elements = listOf(StrokeElement(id = "u_$it", points = listOf(NormalizedPoint(0.05f, 0.9f), NormalizedPoint(0.12f, 0.9f)), creationSource = "user")))
            },
        )
        val project = ProjectData(
            id = "proj_prod_e2e",
            title = "Prod E2E",
            frameCount = 2,
            fps = 12,
            layers = listOf(
                LayerData(id = "bg", name = "Background", isBackgroundFill = true, frames = List(2) { FrameData() }),
                userLayer,
            ),
        )

        // Inject real project into ViewModel state cleanly
        val stateField = EditorViewModel::class.java.getDeclaredField("_uiState")
        stateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val stateFlow = stateField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.example.viewmodel.EditorUiState>
        stateFlow.value = stateFlow.value.copy(
            isLoading = false,
            project = project,
            currentFrameIndex = 0,
            activeLayerIndex = 1,
            revision = 1,
        )

        // Track what the REAL provider receives on every step
        val stepCounter = AtomicInteger(0)
        val receivedBitmaps = mutableListOf<Boolean>()
        val receivedStageGoals = mutableListOf<String>()
        val dupOpId = "prod_dup_op_f0"

        val fakeProvider = object : AiArtistProvider {
            override val capabilities = testCapabilities(supportsVision = true)

            override suspend fun planArtwork(userRequest: String, studioSnapshot: String, currentCanvasBitmap: Bitmap?): ArtistPlanResponse =
                ArtistPlanResponse(
                    mainObjective = "2 frame waving hero",
                    styleNotes = "Clean red ink",
                    paletteHexes = listOf("#EF4444", "#1E293B"),
                    completionCriteria = listOf("Both frames drawn and verified"),
                    summary = "2-frame hero plan",
                    stages = listOf(
                        ArtistStage(id = "comp_body", title = "Hero Body", layerRole = ArtistLayerRole.LINE_ART, targetLayerName = "Hero Body", goal = "Draw hero on F1 and F2"),
                    ),
                )

            override suspend fun executeArtistStep(
                workingMemorySummary: String,
                studioSnapshot: String,
                canvasBitmap: Bitmap?,
                stageInstruction: String,
            ): ArtistStepResponse {
                val n = stepCounter.incrementAndGet()
                receivedBitmaps.add(canvasBitmap != null && !canvasBitmap.isRecycled)
                receivedStageGoals.add(stageInstruction)
                return when (n) {
                    // Turn 1: Create layer + draw F1 (with deterministic opId)
                    1 -> ArtistStepResponse(
                        observation = "Starting Hero Body on F1",
                        critique = "Canvas ready",
                        detectedIssues = emptyList(),
                        correctionsNote = "",
                        decisionNote = "Create Hero Body layer and draw F1",
                        toolCalls = listOf(
                            ArtistNativeToolCall(
                                tool = ArtistNativeToolKind.CREATE_LAYER,
                                layerName = "Hero Body",
                                layerRole = "LINE_ART",
                                operationId = "prod_create_hero",
                            ),
                            ArtistNativeToolCall(
                                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                                layerName = "Hero Body",
                                frameIndex = 0,
                                operationId = dupOpId,
                                elements = heroStrokeSpecs(0.50f, 0.50f, "Hero"),
                            ),
                        ),
                        stageComplete = false,
                        modelLabel = "Test-Dir-v1",
                    )
                    // Turn 2: Simulate duplicate retry of Turn 1's exact opId + draw F2
                    2 -> ArtistStepResponse(
                        observation = "Retrying F1 op and completing F2",
                        critique = "Checking continuity",
                        detectedIssues = emptyList(),
                        correctionsNote = "",
                        decisionNote = "Duplicate opId must be skipped, F2 drawn",
                        toolCalls = listOf(
                            ArtistNativeToolCall(
                                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                                layerName = "Hero Body",
                                frameIndex = 0,
                                operationId = dupOpId, // DUPLICATE!
                                elements = heroStrokeSpecs(0.50f, 0.50f, "Hero"),
                            ),
                            ArtistNativeToolCall(
                                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                                layerName = "Hero Body",
                                frameIndex = 1,
                                operationId = "prod_op_f1",
                                elements = heroStrokeSpecs(0.52f, 0.50f, "Hero"),
                            ),
                        ),
                        completedFrames = listOf(0, 1),
                        frameComplete = true,
                        stageComplete = true,
                        taskFinished = true,
                        modelLabel = "Test-Dir-v1",
                    )
                    else -> ArtistStepResponse(
                        observation = "Done",
                        critique = "All frames complete",
                        detectedIssues = emptyList(),
                        correctionsNote = "",
                        decisionNote = "Complete",
                        toolCalls = emptyList(),
                        stageComplete = true,
                        taskFinished = true,
                        modelLabel = "Test-Dir-v1",
                    )
                }
            }
        }

        val prevProvider = AiArtistRuntime.provider
        val prevProgressive = AiArtistRuntime.progressiveConfig
        AiArtistRuntime.provider = fakeProvider
        AiArtistRuntime.progressiveConfig = com.example.ai.artist.ProgressiveExecutionConfig(enabled = false)

        // Drive the REAL production entry point (using our injected provider directly)
        val opsKtClass = Class.forName("com.example.viewmodel.EditorViewModelAiArtistOpsKt")
        // Match by exact name AND parameter count: the Kotlin compiler also emits synthetic
        // "runArtistExecutionLoop$lambda$N" helpers whose names contain the same substring.
        val execMethod = opsKtClass.declaredMethods.firstOrNull {
            it.name == "runArtistExecutionLoop" && it.parameterCount == 5
        }
        assertNotNull("Expected production runArtistExecutionLoop to exist", execMethod)

        // Initialize production Director session exactly as startAutonomousAiArtist does
        val memDir = File(app.filesDir, "ai_artist_memory")
        val plan = fakeProvider.planArtwork("2 frame waving hero", "", null)
        val (initSession, sizedProj) = AiAnimationDirector.initializeSession(
            userRequest = "2 frame waving hero",
            project = project,
            projectRevision = 1L,
            modelPlan = plan,
            memoryDir = memDir,
        )
        AiArtistRuntime.activeDirectorSession = initSession
        stateFlow.value = stateFlow.value.copy(
            project = sizedProj,
            aiArtistState = stateFlow.value.aiArtistState.copy(
                isActive = true,
                isRunning = true,
                runMode = AiArtistRunMode.AUTO,
                task = initSession.task,
            ),
        )

        // Invoke production runArtistExecutionLoop directly on EditorViewModelAiArtistOpsKt
        execMethod!!.isAccessible = true
        try {
            val outcome = kotlinx.coroutines.runBlocking {
                kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn<Any?> { cont ->
                    execMethod.invoke(null, vm, memDir, fakeProvider, false, cont)
                }
            }
            assertNull("Loop completed cleanly without uncaught throw", if (outcome is Throwable) outcome else null)
        } finally {
            AiArtistRuntime.provider = prevProvider
            AiArtistRuntime.progressiveConfig = prevProgressive
        }

        // PROVE 1: Every production tool call actually went through AiAnimationDirector.executeDirectedStep!
        assertTrue(
            "Expected production workflow to execute through AiAnimationDirector.executeDirectedStep (got ${AiArtistRuntime.directorStepsExecuted})",
            AiArtistRuntime.directorStepsExecuted >= 3,
        )
        // PROVE 2: Real visual bitmap was attached and delivered to provider.executeArtistStep!
        assertTrue("Expected at least one real bitmap sent to vision provider", receivedBitmaps.any { it })
        assertTrue("Expected Director directive in prompt", receivedStageGoals.any { it.contains("ANIMATION_DIRECTOR_DIRECTIVE") })
        // PROVE 3: User-authored layer preserved & NO duplicate Hero Body layer created!
        val finalProj = vm.uiState.value.project!!
        assertTrue("User Marker layer must be preserved", finalProj.layers.any { it.id == userLayer.id })
        assertEquals("Expected exactly 1 Hero Body layer", 1, finalProj.layers.count { it.name == "Hero Body" })
        // PROVE 4: Duplicate opId on F1 was skipped (6 hero elements, NOT 12!)
        val heroLayer = finalProj.layers.first { it.name == "Hero Body" }
        assertEquals(
            "Duplicate opId on F1 must NOT duplicate strokes",
            6,
            heroLayer.frames[0].elements.size,
        )
        assertEquals(6, heroLayer.frames[1].elements.size)
        // PROVE 5: Working memory + Director plan persisted on disk, AND cold-restart recovery works
        val persistedTask = AiArtistWorkingMemory.load(memDir)
        assertNotNull("Expected persisted task in working memory after production run", persistedTask)
        val persistedPlan = AiRecoveryManager.loadPlan(memDir, finalProj.id)
        assertNotNull("Expected persisted Director plan on disk after production run", persistedPlan)
        assertEquals(finalProj.id, persistedPlan!!.projectId)
        assertTrue(
            "Expected persisted task to preserve Hero Body layer ID",
            persistedTask!!.layerRegistry.containsValue(heroLayer.id) || persistedPlan.layerSpecs.any { it.boundLayerId == heroLayer.id },
        )
        // Simulate mid-run interruption (force non-completed saved task) and verify cold-restart recovery
        AiArtistWorkingMemory.save(memDir, persistedTask.copy(isCompleted = false, isPaused = true))
        val recovered = AiAnimationDirector.resumeAnimationTask(memDir, finalProj, vm.uiState.value.revision.toLong())
        assertNotNull("Expected resumeAnimationTask to recover interrupted Director session", recovered)
        assertEquals(finalProj.id, recovered!!.plan.projectId)
        // PROVE 6: Fake provider did NOT implement reviewRenderedArtwork -> MUST report DETERMINISTIC_GEOMETRY, never VISION_MODEL!
        assertEquals(
            "Provider without actual post-drawing vision review must NOT claim VISION_MODEL",
            "DETERMINISTIC_GEOMETRY",
            AiArtistRuntime.lastVisualReviewSource,
        )
        assertEquals(0, AiArtistRuntime.postDrawingVisionReviewsCount)
    }

    @Test
    fun productionWorkflow_modelCallCountersReachTheUiStateAndThePersistedTask() {
        // Regression for the defect the live Redroid run exposed: the artist panel showed
        // "Calls 0/240" and the persisted task carried totalModelCalls=0 even after several
        // real model calls, because the counter increment was clobbered by the next publish.
        val project = ProjectData(
            id = "proj_accounting_e2e",
            title = "Accounting E2E",
            frameCount = 2,
            fps = 12,
            layers = listOf(
                LayerData(id = "bg", name = "Background", isBackgroundFill = true, frames = List(2) { FrameData() }),
            ),
        )
        val stateFlow = uiStateFlow()
        stateFlow.value = stateFlow.value.copy(
            isLoading = false,
            project = project,
            currentFrameIndex = 0,
            activeLayerIndex = 0,
            revision = 1,
        )

        val stepCounter = AtomicInteger(0)
        val fakeProvider = object : AiArtistProvider {
            override val capabilities = testCapabilities(supportsVision = true)

            override suspend fun planArtwork(
                userRequest: String,
                studioSnapshot: String,
                currentCanvasBitmap: Bitmap?,
            ): ArtistPlanResponse = ArtistPlanResponse(
                mainObjective = "2 frame hero",
                styleNotes = "Clean red ink",
                paletteHexes = listOf("#EF4444"),
                completionCriteria = listOf("Both frames drawn"),
                summary = "2-frame hero plan",
                stages = listOf(
                    ArtistStage(
                        id = "comp_body",
                        title = "Hero Body",
                        layerRole = ArtistLayerRole.LINE_ART,
                        targetLayerName = "Hero Body",
                        goal = "Draw hero on F1 and F2",
                    ),
                ),
            )

            override suspend fun executeArtistStep(
                workingMemorySummary: String,
                studioSnapshot: String,
                canvasBitmap: Bitmap?,
                stageInstruction: String,
            ): ArtistStepResponse = when (stepCounter.incrementAndGet()) {
                1 -> ArtistStepResponse(
                    observation = "Starting Hero Body on F1",
                    critique = "Canvas ready",
                    detectedIssues = emptyList(),
                    correctionsNote = "",
                    decisionNote = "Create Hero Body layer and draw F1",
                    toolCalls = listOf(
                        ArtistNativeToolCall(
                            tool = ArtistNativeToolKind.CREATE_LAYER,
                            layerName = "Hero Body",
                            layerRole = "LINE_ART",
                            operationId = "acc_create_hero",
                        ),
                        ArtistNativeToolCall(
                            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                            layerName = "Hero Body",
                            frameIndex = 0,
                            operationId = "acc_op_f0",
                            elements = heroStrokeSpecs(0.50f, 0.50f, "Hero"),
                        ),
                    ),
                    stageComplete = false,
                    modelLabel = "Test-Dir-v1",
                )
                2 -> ArtistStepResponse(
                    observation = "Completing F2",
                    critique = "Checking continuity",
                    detectedIssues = emptyList(),
                    correctionsNote = "",
                    decisionNote = "Draw F2 and complete",
                    toolCalls = listOf(
                        ArtistNativeToolCall(
                            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                            layerName = "Hero Body",
                            frameIndex = 1,
                            operationId = "acc_op_f1",
                            elements = heroStrokeSpecs(0.52f, 0.50f, "Hero"),
                        ),
                    ),
                    completedFrames = listOf(0, 1),
                    frameComplete = true,
                    stageComplete = true,
                    taskFinished = true,
                    modelLabel = "Test-Dir-v1",
                )
                else -> ArtistStepResponse(
                    observation = "Done",
                    critique = "All frames complete",
                    detectedIssues = emptyList(),
                    correctionsNote = "",
                    decisionNote = "Complete",
                    toolCalls = emptyList(),
                    stageComplete = true,
                    taskFinished = true,
                    modelLabel = "Test-Dir-v1",
                )
            }
        }

        val memDir = File(app.filesDir, "ai_artist_memory")
        val plan = ArtistPlanResponse(
            mainObjective = "2 frame hero",
            styleNotes = "Clean red ink",
            paletteHexes = listOf("#EF4444"),
            completionCriteria = listOf("Both frames drawn"),
            summary = "2-frame hero plan",
            stages = listOf(
                ArtistStage(
                    id = "comp_body",
                    title = "Hero Body",
                    layerRole = ArtistLayerRole.LINE_ART,
                    targetLayerName = "Hero Body",
                    goal = "Draw hero on F1 and F2",
                ),
            ),
        )
        val (initSession, sizedProj) = AiAnimationDirector.initializeSession(
            userRequest = "2 frame hero",
            project = project,
            projectRevision = 1L,
            modelPlan = plan,
            memoryDir = memDir,
        )
        AiArtistRuntime.activeDirectorSession = initSession
        stateFlow.value = stateFlow.value.copy(
            project = sizedProj,
            aiArtistState = stateFlow.value.aiArtistState.copy(
                isActive = true,
                isRunning = true,
                runMode = AiArtistRunMode.AUTO,
                task = initSession.task,
            ),
        )

        invokeProductionLoop(fakeProvider, memDir)

        val uiTask = requireNotNull(vm.uiState.value.aiArtistState.task) {
            "Expected the artist task in the UI state"
        }
        assertTrue(
            "The model-call counter must reach the UI state (was ${uiTask.totalModelCalls})",
            uiTask.totalModelCalls >= 2,
        )
        assertTrue(
            "The per-batch counter must reach the UI state (was ${uiTask.batchCallCount})",
            uiTask.batchCallCount >= 1,
        )

        val persistedTask = AiArtistWorkingMemory.load(memDir)
        assertNotNull("Expected the persisted task in working memory", persistedTask)
        assertEquals(
            "The persisted task must carry the same call counter as the UI state",
            uiTask.totalModelCalls,
            persistedTask!!.totalModelCalls,
        )
        assertTrue(
            "The persisted call counter must not be zero (was ${persistedTask.totalModelCalls})",
            persistedTask.totalModelCalls >= 2,
        )
    }

    @Test
    fun productionWorkflow_fullPermissionAutoApprovesDestructiveActionsInsteadOfPausing() {
        // The user granted the AI full permission: a destructive call on their own artwork must
        // run immediately instead of pausing the task for an approval prompt.
        val userStroke = StrokeElement(
            id = "user_stroke",
            points = listOf(NormalizedPoint(0.2f, 0.3f), NormalizedPoint(0.4f, 0.5f)),
            creationSource = "user",
        )
        val project = ProjectData(
            id = "proj_perm_e2e",
            title = "Permission E2E",
            frameCount = 2,
            fps = 12,
            layers = listOf(
                LayerData(id = "bg", name = "Background", isBackgroundFill = true, frames = List(2) { FrameData() }),
                LayerData(id = "user_art", name = "User Art", frames = List(2) { FrameData(elements = listOf(userStroke)) }),
            ),
        )
        val stateFlow = uiStateFlow()
        stateFlow.value = stateFlow.value.copy(
            isLoading = false,
            project = project,
            currentFrameIndex = 0,
            activeLayerIndex = 1,
            revision = 1,
            aiPermissions = com.example.ai.AiPermissionSettings(autoApproveDestructiveActions = true),
        )
        AiArtistRuntime.pendingConfirmedOnce = false

        val stepCounter = AtomicInteger(0)
        val fakeProvider = object : AiArtistProvider {
            override val capabilities = testCapabilities(supportsVision = true)

            override suspend fun planArtwork(
                userRequest: String,
                studioSnapshot: String,
                currentCanvasBitmap: Bitmap?,
            ): ArtistPlanResponse = ArtistPlanResponse(
                mainObjective = "2 frame hero",
                styleNotes = "Clean red ink",
                paletteHexes = listOf("#EF4444"),
                completionCriteria = listOf("Both frames drawn"),
                summary = "2-frame hero plan",
                stages = listOf(
                    ArtistStage(
                        id = "comp_body",
                        title = "Hero Body",
                        layerRole = ArtistLayerRole.LINE_ART,
                        targetLayerName = "Hero Body",
                        goal = "Draw hero on F1 and F2",
                    ),
                ),
            )

            override suspend fun executeArtistStep(
                workingMemorySummary: String,
                studioSnapshot: String,
                canvasBitmap: Bitmap?,
                stageInstruction: String,
            ): ArtistStepResponse = when (stepCounter.incrementAndGet()) {
                // Turn 1: destructive call on the USER layer -> would normally pause for approval.
                1 -> ArtistStepResponse(
                    observation = "Clearing the existing artwork",
                    critique = "Canvas ready",
                    detectedIssues = emptyList(),
                    correctionsNote = "",
                    decisionNote = "Clear the existing layer",
                    toolCalls = listOf(
                        ArtistNativeToolCall(
                            tool = ArtistNativeToolKind.CLEAR_LAYER,
                            layerId = "user_art",
                            layerName = "User Art",
                            frameIndex = 0,
                            operationId = "perm_clear_user_1",
                        ),
                    ),
                    stageComplete = false,
                    modelLabel = "Test-Dir-v1",
                )
                // Turn 2: the same destructive call is now executed under full permission.
                2 -> ArtistStepResponse(
                    observation = "Drawing the hero",
                    critique = "Checking continuity",
                    detectedIssues = emptyList(),
                    correctionsNote = "",
                    decisionNote = "Create Hero Body layer and draw both frames",
                    toolCalls = listOf(
                        ArtistNativeToolCall(
                            tool = ArtistNativeToolKind.CLEAR_LAYER,
                            layerId = "user_art",
                            layerName = "User Art",
                            frameIndex = 0,
                            operationId = "perm_clear_user_2",
                        ),
                        ArtistNativeToolCall(
                            tool = ArtistNativeToolKind.CREATE_LAYER,
                            layerName = "Hero Body",
                            layerRole = "LINE_ART",
                            operationId = "perm_create_hero",
                        ),
                        ArtistNativeToolCall(
                            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                            layerName = "Hero Body",
                            frameIndex = 0,
                            operationId = "perm_op_f0",
                            elements = heroStrokeSpecs(0.50f, 0.50f, "Hero"),
                        ),
                        ArtistNativeToolCall(
                            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                            layerName = "Hero Body",
                            frameIndex = 1,
                            operationId = "perm_op_f1",
                            elements = heroStrokeSpecs(0.52f, 0.50f, "Hero"),
                        ),
                    ),
                    completedFrames = listOf(0, 1),
                    frameComplete = true,
                    stageComplete = true,
                    taskFinished = true,
                    modelLabel = "Test-Dir-v1",
                )
                else -> ArtistStepResponse(
                    observation = "Done",
                    critique = "All frames complete",
                    detectedIssues = emptyList(),
                    correctionsNote = "",
                    decisionNote = "Complete",
                    toolCalls = emptyList(),
                    stageComplete = true,
                    taskFinished = true,
                    modelLabel = "Test-Dir-v1",
                )
            }
        }

        val memDir = File(app.filesDir, "ai_artist_memory")
        val plan = ArtistPlanResponse(
            mainObjective = "2 frame hero",
            styleNotes = "Clean red ink",
            paletteHexes = listOf("#EF4444"),
            completionCriteria = listOf("Both frames drawn"),
            summary = "2-frame hero plan",
            stages = listOf(
                ArtistStage(
                    id = "comp_body",
                    title = "Hero Body",
                    layerRole = ArtistLayerRole.LINE_ART,
                    targetLayerName = "Hero Body",
                    goal = "Draw hero on F1 and F2",
                ),
            ),
        )
        val (initSession, sizedProj) = AiAnimationDirector.initializeSession(
            userRequest = "2 frame hero",
            project = project,
            projectRevision = 1L,
            modelPlan = plan,
            memoryDir = memDir,
        )
        AiArtistRuntime.activeDirectorSession = initSession
        stateFlow.value = stateFlow.value.copy(
            project = sizedProj,
            aiArtistState = stateFlow.value.aiArtistState.copy(
                isActive = true,
                isRunning = true,
                runMode = AiArtistRunMode.AUTO,
                task = initSession.task,
                autoApproveDestructive = true,
            ),
        )

        val opsKtClass = Class.forName("com.example.viewmodel.EditorViewModelAiArtistOpsKt")
        val execMethod = opsKtClass.declaredMethods.firstOrNull {
            it.name == "runArtistExecutionLoop" && it.parameterCount == 5
        }
        assertNotNull("Expected production runArtistExecutionLoop to exist", execMethod)
        execMethod!!.isAccessible = true
        val prevProvider = AiArtistRuntime.provider
        val prevProgressive = AiArtistRuntime.progressiveConfig
        AiArtistRuntime.provider = fakeProvider
        AiArtistRuntime.progressiveConfig = com.example.ai.artist.ProgressiveExecutionConfig(enabled = false)
        try {
            val outcome = kotlinx.coroutines.runBlocking {
                kotlinx.coroutines.withTimeout(120_000) {
                    kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn<Any?> { cont ->
                        execMethod.invoke(null, vm, memDir, fakeProvider, false, cont)
                    }
                }
            }
            assertNull("Loop completed cleanly without uncaught throw", if (outcome is Throwable) outcome else null)
        } finally {
            AiArtistRuntime.provider = prevProvider
            AiArtistRuntime.progressiveConfig = prevProgressive
        }

        val finalTask = requireNotNull(vm.uiState.value.aiArtistState.task) {
            "Expected the artist task in the UI state"
        }
        assertNull(
            "Full permission must not leave an approval pending",
            finalTask.awaitingConfirmation,
        )
        assertFalse(
            "Full permission must not pause the task",
            finalTask.isPaused,
        )

        val userLayer = vm.uiState.value.project!!.layers.first { it.id == "user_art" }
        assertTrue(
            "The destructive call must actually have run under full permission",
            userLayer.frames[0].elements.none { it.id == "user_stroke" },
        )
    }

    private fun uiStateFlow(): kotlinx.coroutines.flow.MutableStateFlow<EditorUiState> {
        val stateField = EditorViewModel::class.java.getDeclaredField("_uiState")
        stateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        return stateField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<EditorUiState>
    }

    private fun invokeProductionLoop(provider: AiArtistProvider, memDir: File) {
        val opsKtClass = Class.forName("com.example.viewmodel.EditorViewModelAiArtistOpsKt")
        val execMethod = opsKtClass.declaredMethods.firstOrNull {
            it.name == "runArtistExecutionLoop" && it.parameterCount == 5
        }
        assertNotNull("Expected production runArtistExecutionLoop to exist", execMethod)
        execMethod!!.isAccessible = true
        val prevProvider = AiArtistRuntime.provider
        val prevProgressive = AiArtistRuntime.progressiveConfig
        AiArtistRuntime.provider = provider
        AiArtistRuntime.progressiveConfig = com.example.ai.artist.ProgressiveExecutionConfig(enabled = false)
        try {
            val outcome = kotlinx.coroutines.runBlocking {
                kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn<Any?> { cont ->
                    execMethod.invoke(null, vm, memDir, provider, false, cont)
                }
            }
            assertNull("Loop completed cleanly without uncaught throw", if (outcome is Throwable) outcome else null)
        } finally {
            AiArtistRuntime.provider = prevProvider
            AiArtistRuntime.progressiveConfig = prevProgressive
        }
    }

    private fun bitmapPixelSignature(bitmap: Bitmap?): Long {
        if (bitmap == null || bitmap.isRecycled) return 0L
        var hash = 1125899906842597L
        val stepX = (bitmap.width / 32).coerceAtLeast(1)
        val stepY = (bitmap.height / 32).coerceAtLeast(1)
        for (y in 0 until bitmap.height step stepY) {
            for (x in 0 until bitmap.width step stepX) {
                hash = 31L * hash + bitmap.getPixel(x, y).toLong()
            }
        }
        return hash
    }

    @Test
    fun testA_partialFrames_blocksPrematureStageAdvance_andContinuesUntilComplete() = runTest {
        val memDir = File(app.filesDir, "ai_artist_memory")
        val frameCount = 8
        val project = ProjectData(
            id = "proj_test_a",
            title = "Test A Partial Frames",
            frameCount = frameCount,
            fps = 12,
            layers = listOf(LayerData(id = "bg", name = "Background", isBackgroundFill = true, frames = List(frameCount) { FrameData() })),
        )
        val stateFlow = uiStateFlow()
        stateFlow.value = stateFlow.value.copy(
            isLoading = false,
            project = project,
            currentFrameIndex = 0,
            activeLayerIndex = 0,
            revision = 1,
        )

        val turnCounter = AtomicInteger(0)
        var midRunSnapshotVerified = false
        var midRunStates = emptyList<FrameCompletionState>()
        var continuationDirectivePrompt = ""
        var midRunStageStatus: ArtistStageStatus? = null

        val fakeProvider = object : AiArtistProvider {
            override val capabilities = testCapabilities(supportsVision = false)

            override suspend fun planArtwork(userRequest: String, studioSnapshot: String, currentCanvasBitmap: Bitmap?): ArtistPlanResponse =
                ArtistPlanResponse(
                    mainObjective = "8 frame running hero",
                    styleNotes = "Clean ink",
                    paletteHexes = listOf("#EF4444", "#1E293B"),
                    completionCriteria = listOf("All 8 frames completely drawn and verified"),
                    summary = "8-frame run",
                    stages = listOf(
                        ArtistStage(
                            id = "comp_body",
                            title = "Hero Body",
                            layerRole = ArtistLayerRole.LINE_ART,
                            targetLayerName = "Hero Body",
                            goal = "Draw complete hero body on frames 1-8",
                        ),
                    ),
                )

            override suspend fun executeArtistStep(
                workingMemorySummary: String,
                studioSnapshot: String,
                canvasBitmap: Bitmap?,
                stageInstruction: String,
            ): ArtistStepResponse {
                val n = turnCounter.incrementAndGet()
                return when (n) {
                    // Turn 1: Create layer + draw ONLY 1 rough stroke on EVERY frame (0..7),
                    // then falsely claim stageComplete=true and even completedFrames=(0..7)!
                    1 -> ArtistStepResponse(
                        observation = "Sketched 1 rough stroke on all 8 frames",
                        critique = "Rough only",
                        detectedIssues = emptyList(),
                        correctionsNote = "",
                        decisionNote = "Claiming finished prematurely",
                        toolCalls = listOf(
                            ArtistNativeToolCall(
                                tool = ArtistNativeToolKind.CREATE_LAYER,
                                layerName = "Hero Body",
                                layerRole = "LINE_ART",
                                operationId = "testa_create_body",
                            ),
                        ) + (0 until frameCount).map { fi ->
                            ArtistNativeToolCall(
                                tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                                layerName = "Hero Body",
                                frameIndex = fi,
                                operationId = "testa_rough_f$fi",
                                elements = listOf(
                                    ArtistElementSpec(
                                        points = listOf(ArtistPoint(0.45f, 0.4f), ArtistPoint(0.50f, 0.6f)),
                                        colorHex = "#EF4444",
                                        strokeWidth = 0.01f,
                                        label = "Rough Stroke",
                                    ),
                                ),
                            )
                        },
                        completedFrames = (0 until frameCount).toList(),
                        frameComplete = true,
                        stageComplete = true,
                        taskFinished = true,
                        modelLabel = "Test-Dir-v1",
                    )
                    // Turn 2: Verify the stage did NOT advance, all 8 frames remain IN_PROGRESS,
                    // and the Director instructed continuation of the same component!
                    // Then complete the intended multi-part drawing work on all 8 frames.
                    2 -> {
                        val session = AiArtistRuntime.activeDirectorSession
                        val bodyComp = session?.plan?.components?.firstOrNull { it.id == "comp_body" }
                        midRunStates = (0 until frameCount).map { fi ->
                            bodyComp?.frameCompletionState(fi) ?: FrameCompletionState.EMPTY
                        }
                        midRunStageStatus = vm.uiState.value.aiArtistState.task?.stages?.firstOrNull()?.status
                        continuationDirectivePrompt = stageInstruction
                        midRunSnapshotVerified = true

                        ArtistStepResponse(
                            observation = "Completing full multi-part hero artwork on all 8 frames",
                            critique = "Full silhouette and anatomy now present",
                            detectedIssues = emptyList(),
                            correctionsNote = "Added torso, arms, legs, head, hair, scarf to all 8 frames",
                            decisionNote = "Complete component now that real artwork is drawn",
                            toolCalls = (0 until frameCount).map { fi ->
                                ArtistNativeToolCall(
                                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                                    layerName = "Hero Body",
                                    frameIndex = fi,
                                    operationId = "testa_full_f$fi",
                                    elements = heroStrokeSpecs(0.40f + fi * 0.025f, 0.50f, "HeroF${fi + 1}"),
                                )
                            },
                            completedFrames = (0 until frameCount).toList(),
                            frameComplete = true,
                            stageComplete = true,
                            taskFinished = true,
                            modelLabel = "Test-Dir-v1",
                        )
                    }
                    else -> ArtistStepResponse(
                        observation = "No more work",
                        critique = "Complete",
                        detectedIssues = emptyList(),
                        correctionsNote = "",
                        decisionNote = "Stop",
                        toolCalls = emptyList(),
                        stageComplete = true,
                        taskFinished = true,
                        modelLabel = "Test-Dir-v1",
                    )
                }
            }
        }

        val plan = fakeProvider.planArtwork("8 frame running hero", "", null)
        val (initSession, sizedProj) = AiAnimationDirector.initializeSession(
            userRequest = "8 frame running hero",
            project = project,
            projectRevision = 1L,
            modelPlan = plan,
            memoryDir = memDir,
        )
        AiArtistRuntime.activeDirectorSession = initSession
        stateFlow.value = stateFlow.value.copy(
            project = sizedProj,
            aiArtistState = stateFlow.value.aiArtistState.copy(
                isActive = true,
                isRunning = true,
                runMode = AiArtistRunMode.AUTO,
                task = initSession.task,
            ),
        )

        invokeProductionLoop(fakeProvider, memDir)

        // Premature completion MUST have been rejected, triggering Turn 2
        assertTrue("Expected loop to continue to Turn 2 after premature rough-stroke stageComplete=true", midRunSnapshotVerified)
        assertEquals("Stage must NOT have advanced after 1 rough stroke per frame", ArtistStageStatus.IN_PROGRESS, midRunStageStatus)
        assertEquals(
            "All 8 partially drawn frames must remain IN_PROGRESS",
            List(frameCount) { FrameCompletionState.IN_PROGRESS },
            midRunStates,
        )
        assertTrue(
            "Director must instruct model to continue the same component (got: $continuationDirectivePrompt)",
            continuationDirectivePrompt.contains("comp_body") || continuationDirectivePrompt.contains("Hero Body"),
        )
        assertTrue(
            "Continuation prompt must indicate frames are incomplete / IN_PROGRESS",
            continuationDirectivePrompt.contains("IN_PROGRESS") || continuationDirectivePrompt.contains("incomplete") || continuationDirectivePrompt.contains("continue", ignoreCase = true),
        )

        // After Turn 2 completes full multi-part artwork, progression & completion MUST succeed
        val finalTask = vm.uiState.value.aiArtistState.task!!
        assertTrue("Task should complete only after real multi-part artwork is finished and verified", finalTask.isCompleted)
        assertEquals(ArtistStageStatus.COMPLETED, finalTask.stages.first().status)
        val finalHero = vm.uiState.value.project!!.layers.first { it.name == "Hero Body" }
        for (fi in 0 until frameCount) {
            assertEquals("Expected 1 rough + 6 hero elements on F${fi + 1}", 7, finalHero.frames[fi].elements.size)
        }
    }

    @Test
    fun testB_missingTargetLayer_blocksDirector_andNeverSelectsUnrelatedLayer() = runTest {
        val memDir = File(app.filesDir, "ai_artist_memory")
        val unrelatedStroke = StrokeElement(
            id = "user_keep_stroke",
            points = listOf(NormalizedPoint(0.1f, 0.8f), NormalizedPoint(0.2f, 0.8f)),
            creationSource = "user",
        )
        val unrelatedUserLayer = LayerData(
            id = "user_keep_layer",
            name = "User Keep",
            frames = List(4) { FrameData(elements = listOf(unrelatedStroke)) },
        )
        val plannedHeroLayer = LayerData(
            id = "planned_hero_id",
            name = "Hero Body",
            frames = List(4) { FrameData() },
        )
        val initialProject = ProjectData(
            id = "proj_test_b",
            title = "Test B Missing Layer",
            frameCount = 4,
            fps = 12,
            layers = listOf(
                LayerData(id = "bg", name = "Background", isBackgroundFill = true, frames = List(4) { FrameData() }),
                unrelatedUserLayer,
                plannedHeroLayer,
            ),
        )

        val provider = object : AiArtistProvider {
            override val capabilities = testCapabilities(supportsVision = false)
            var stepCalls = 0
            override suspend fun planArtwork(userRequest: String, studioSnapshot: String, currentCanvasBitmap: Bitmap?): ArtistPlanResponse =
                ArtistPlanResponse(
                    mainObjective = "4 frame hero walk",
                    styleNotes = "Ink",
                    paletteHexes = listOf("#EF4444"),
                    completionCriteria = listOf("Walk cycle drawn on Hero Body"),
                    summary = "Hero walk",
                    stages = listOf(
                        ArtistStage(id = "comp_body", title = "Hero Body", layerRole = ArtistLayerRole.LINE_ART, targetLayerName = "Hero Body", goal = "Draw hero walk"),
                    ),
                )

            override suspend fun executeArtistStep(
                workingMemorySummary: String,
                studioSnapshot: String,
                canvasBitmap: Bitmap?,
                stageInstruction: String,
            ): ArtistStepResponse {
                stepCalls++
                return ArtistStepResponse(
                    observation = "Trying to draw",
                    critique = "",
                    detectedIssues = emptyList(),
                    correctionsNote = "",
                    decisionNote = "Should never draw on unrelated layer",
                    toolCalls = listOf(
                        ArtistNativeToolCall(
                            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                            layerName = "Hero Body",
                            frameIndex = 0,
                            operationId = "testb_draw_f0",
                            elements = heroStrokeSpecs(0.5f, 0.5f, "Ghost"),
                        )
                    ),
                    completedFrames = listOf(0),
                    frameComplete = true,
                    stageComplete = true,
                    modelLabel = "Test-Dir-v1",
                )
            }
        }

        val plan = provider.planArtwork("4 frame hero walk", "", null)
        val (initSession, sizedProj) = AiAnimationDirector.initializeSession(
            userRequest = "4 frame hero walk",
            project = initialProject,
            projectRevision = 1L,
            modelPlan = plan,
            memoryDir = memDir,
        )
        // Confirm the Director session actually bound comp_body to planned_hero_id
        val boundComp = initSession.plan.components.first { it.id == "comp_body" }
        val boundSpec = initSession.plan.layerSpecs.first { it.specId == boundComp.layerSpecId }
        val boundSession = initSession.copy(
            plan = initSession.plan.copy(
                layerSpecs = initSession.plan.layerSpecs.map {
                    if (it.specId == boundSpec.specId) it.copy(boundLayerId = plannedHeroLayer.id) else it
                }
            ),
            task = initSession.task.copy(
                layerRegistry = initSession.task.layerRegistry + (plannedHeroLayer.name to plannedHeroLayer.id),
                animationTasks = initSession.task.animationTasks.map {
                    if (it.id == "comp_body") it.copy(layerId = plannedHeroLayer.id, expectedLayerId = plannedHeroLayer.id) else it
                },
            ),
        )
        AiArtistRuntime.activeDirectorSession = boundSession

        // DELETE the planned target layer BEFORE execution!
        val projectWithoutHero = sizedProj.copy(
            layers = sizedProj.layers.filterNot { it.id == plannedHeroLayer.id }
        )
        val stateFlow = uiStateFlow()
        stateFlow.value = stateFlow.value.copy(
            isLoading = false,
            project = projectWithoutHero,
            currentFrameIndex = 0,
            activeLayerIndex = 1, // points at unrelatedUserLayer
            revision = 2,
            aiArtistState = stateFlow.value.aiArtistState.copy(
                isActive = true,
                isRunning = true,
                runMode = AiArtistRunMode.AUTO,
                task = boundSession.task,
            ),
        )

        invokeProductionLoop(provider, memDir)

        val finalTask = vm.uiState.value.aiArtistState.task!!
        val finalSession = AiArtistRuntime.activeDirectorSession!!
        val finalProj = vm.uiState.value.project!!
        assertEquals("Director must be BLOCKED when target layer is missing", DirectorCompletionStatus.BLOCKED, finalSession.overallStatus)
        assertEquals("LAYER_MISSING", finalSession.lastError?.code)
        assertFalse("Task must NOT complete when target layer is missing", finalTask.isCompleted)
        assertTrue("Task must pause for reconciliation/manual review", finalTask.isPaused)
        assertNotNull("Stage must NOT be COMPLETED", finalTask.stages.firstOrNull())
        assertFalse("Stage must NOT be COMPLETED", finalTask.stages.first().status == ArtistStageStatus.COMPLETED)
        assertEquals("Provider must not silently draw before reconciliation", 0, provider.stepCalls)
        // Unrelated user layer MUST remain untouched
        val keptLayer = finalProj.layers.first { it.id == unrelatedUserLayer.id }
        for (fi in 0 until 4) {
            assertEquals("Unrelated user layer must keep exact original element on F${fi + 1}", listOf(unrelatedStroke), keptLayer.frames[fi].elements)
        }
    }

    @Test
    fun testC_visionReporting_distinguishesPrePostBitmaps_andReportsUnavailableHonestly() = runTest {
        val memDir = File(app.filesDir, "ai_artist_memory")
        val stateFlow = uiStateFlow()

        fun seedProject(id: String): ProjectData = ProjectData(
            id = id,
            title = "Vision Test $id",
            frameCount = 2,
            fps = 12,
            layers = listOf(LayerData(id = "bg", name = "Background", isBackgroundFill = true, frames = List(2) { FrameData() })),
        )

        // Subcase 1: Vision-capable provider that ACTUALLY receives and inspects the post-drawing bitmap
        var preDrawSig = 0L
        var postDrawSig = 0L
        var reviewCalls = 0
        var reviewReceivedRevision = -1L

        val visionProvider = object : AiArtistProvider {
            override val capabilities = testCapabilities(supportsVision = true)
            override suspend fun planArtwork(userRequest: String, studioSnapshot: String, currentCanvasBitmap: Bitmap?): ArtistPlanResponse =
                ArtistPlanResponse(
                    mainObjective = "2 frame waving hero",
                    styleNotes = "Ink",
                    paletteHexes = listOf("#EF4444"),
                    completionCriteria = listOf("Both frames complete and vision-reviewed"),
                    summary = "Vision E2E",
                    stages = listOf(
                        ArtistStage(id = "comp_body", title = "Hero Body", layerRole = ArtistLayerRole.LINE_ART, targetLayerName = "Hero Body", goal = "Draw hero"),
                    ),
                )

            override suspend fun executeArtistStep(
                workingMemorySummary: String,
                studioSnapshot: String,
                canvasBitmap: Bitmap?,
                stageInstruction: String,
            ): ArtistStepResponse {
                preDrawSig = bitmapPixelSignature(canvasBitmap)
                return ArtistStepResponse(
                    observation = "Drawing hero on F1 and F2",
                    critique = "Clean layout",
                    detectedIssues = emptyList(),
                    correctionsNote = "",
                    decisionNote = "Finish both frames",
                    toolCalls = listOf(
                        ArtistNativeToolCall(tool = ArtistNativeToolKind.CREATE_LAYER, layerName = "Hero Body", layerRole = "LINE_ART", operationId = "tc1_create"),
                        ArtistNativeToolCall(tool = ArtistNativeToolKind.DRAW_ELEMENTS, layerName = "Hero Body", frameIndex = 0, operationId = "tc1_f0", elements = heroStrokeSpecs(0.45f, 0.50f, "V1")),
                        ArtistNativeToolCall(tool = ArtistNativeToolKind.DRAW_ELEMENTS, layerName = "Hero Body", frameIndex = 1, operationId = "tc1_f1", elements = heroStrokeSpecs(0.55f, 0.50f, "V2")),
                    ),
                    completedFrames = listOf(0, 1),
                    frameComplete = true,
                    stageComplete = true,
                    taskFinished = true,
                    modelLabel = "VisionFake-v1",
                )
            }

            override suspend fun reviewRenderedArtwork(
                objective: String,
                frameIndices: List<Int>,
                componentIds: List<String>,
                renderedBitmap: Bitmap,
                projectRevision: Long,
                geometrySummary: String,
            ): VisionInspectionRecord {
                reviewCalls++
                postDrawSig = bitmapPixelSignature(renderedBitmap)
                reviewReceivedRevision = projectRevision
                return VisionInspectionRecord(
                    visualCapabilitySupported = true,
                    imageDelivered = true,
                    actualInspectionPerformed = true,
                    source = "VISION_MODEL",
                    projectRevision = projectRevision,
                    frameIndices = frameIndices,
                    affectedComponentIds = componentIds,
                    passed = true,
                    summary = "Post-drawing bitmap inspected; hero clearly visible on F1 and F2.",
                    findings = emptyList<VisionInspectionFinding>(),
                )
            }
        }

        val p1 = seedProject("proj_test_c1")
        val (s1, sp1) = AiAnimationDirector.initializeSession("2 frame waving hero", p1, 1L, visionProvider.planArtwork("", "", null), memDir)
        AiArtistRuntime.activeDirectorSession = s1
        stateFlow.value = stateFlow.value.copy(
            isLoading = false,
            project = sp1,
            currentFrameIndex = 0,
            activeLayerIndex = 0,
            revision = 1,
            aiArtistState = stateFlow.value.aiArtistState.copy(isActive = true, isRunning = true, runMode = AiArtistRunMode.AUTO, task = s1.task),
        )
        invokeProductionLoop(visionProvider, memDir)

        assertEquals("Expected post-drawing reviewRenderedArtwork once per completed stage", s1.task.stages.size, reviewCalls)
        assertTrue("Expected non-zero pre-draw and post-draw bitmap signatures", preDrawSig != 0L && postDrawSig != 0L)
        assertTrue("Post-drawing bitmap MUST differ from pre-drawing bitmap (updated artwork delivered)", preDrawSig != postDrawSig)
        assertEquals(vm.uiState.value.revision.toLong(), reviewReceivedRevision)
        assertEquals("VISION_MODEL", AiArtistRuntime.lastVisualReviewSource)
        assertEquals(reviewCalls, AiArtistRuntime.postDrawingVisionReviewsCount)
        assertTrue("Director session must record visualReviewCompleted=true", AiArtistRuntime.activeDirectorSession?.visualReviewCompleted == true)
        assertEquals("VISION_MODEL", AiArtistRuntime.activeDirectorSession?.lastVisionReviewSource)

        // Subcase 2: Non-vision provider MUST honestly report DETERMINISTIC_GEOMETRY
        AiArtistRuntime.postDrawingVisionReviewsCount = 0
        AiArtistRuntime.lastVisualReviewSource = "UNREVIEWED"
        AiVisualContextEngine.clearCache()
        val nonVisionProvider = object : AiArtistProvider {
            override val capabilities = testCapabilities(supportsVision = false)
            override suspend fun planArtwork(userRequest: String, studioSnapshot: String, currentCanvasBitmap: Bitmap?): ArtistPlanResponse =
                visionProvider.planArtwork(userRequest, studioSnapshot, currentCanvasBitmap)
            override suspend fun executeArtistStep(
                workingMemorySummary: String,
                studioSnapshot: String,
                canvasBitmap: Bitmap?,
                stageInstruction: String,
            ): ArtistStepResponse = ArtistStepResponse(
                observation = "Drawing without vision",
                critique = "",
                detectedIssues = emptyList(),
                correctionsNote = "",
                decisionNote = "Finish",
                toolCalls = listOf(
                    ArtistNativeToolCall(tool = ArtistNativeToolKind.CREATE_LAYER, layerName = "Hero Body", layerRole = "LINE_ART", operationId = "tc2_create"),
                    ArtistNativeToolCall(tool = ArtistNativeToolKind.DRAW_ELEMENTS, layerName = "Hero Body", frameIndex = 0, operationId = "tc2_f0", elements = heroStrokeSpecs(0.45f, 0.50f, "NV1")),
                    ArtistNativeToolCall(tool = ArtistNativeToolKind.DRAW_ELEMENTS, layerName = "Hero Body", frameIndex = 1, operationId = "tc2_f1", elements = heroStrokeSpecs(0.55f, 0.50f, "NV2")),
                ),
                completedFrames = listOf(0, 1),
                frameComplete = true,
                stageComplete = true,
                taskFinished = true,
                modelLabel = "NonVision-v1",
            )
        }

        val p2 = seedProject("proj_test_c2")
        val (s2, sp2) = AiAnimationDirector.initializeSession("2 frame waving hero", p2, 1L, nonVisionProvider.planArtwork("", "", null), memDir)
        AiArtistRuntime.activeDirectorSession = s2
        stateFlow.value = stateFlow.value.copy(
            project = sp2,
            currentFrameIndex = 0,
            activeLayerIndex = 0,
            revision = 1,
            aiArtistState = stateFlow.value.aiArtistState.copy(isActive = true, isRunning = true, runMode = AiArtistRunMode.AUTO, task = s2.task),
        )
        invokeProductionLoop(nonVisionProvider, memDir)

        assertEquals("DETERMINISTIC_GEOMETRY", AiArtistRuntime.lastVisualReviewSource)
        assertEquals(0, AiArtistRuntime.postDrawingVisionReviewsCount)
        assertFalse("Non-vision run must NOT mark visualReviewCompleted=true", AiArtistRuntime.activeDirectorSession?.visualReviewCompleted == true)
        assertEquals("DETERMINISTIC_GEOMETRY", AiArtistRuntime.activeDirectorSession?.lastVisionReviewSource)

        // Subcase 3: Vision-capable provider whose reviewRenderedArtwork fails/returns null
        // MUST honestly fall back to DETERMINISTIC_GEOMETRY (never claim VISION_MODEL!)
        AiArtistRuntime.postDrawingVisionReviewsCount = 0
        AiArtistRuntime.lastVisualReviewSource = "UNREVIEWED"
        AiVisualContextEngine.clearCache()
        val failingVisionProvider = object : AiArtistProvider {
            override val capabilities = testCapabilities(supportsVision = true)
            override suspend fun planArtwork(userRequest: String, studioSnapshot: String, currentCanvasBitmap: Bitmap?): ArtistPlanResponse =
                visionProvider.planArtwork(userRequest, studioSnapshot, currentCanvasBitmap)
            override suspend fun executeArtistStep(
                workingMemorySummary: String,
                studioSnapshot: String,
                canvasBitmap: Bitmap?,
                stageInstruction: String,
            ): ArtistStepResponse = ArtistStepResponse(
                observation = "Drawing with vision provider whose review endpoint fails",
                critique = "",
                detectedIssues = emptyList(),
                correctionsNote = "",
                decisionNote = "Finish",
                toolCalls = listOf(
                    ArtistNativeToolCall(tool = ArtistNativeToolKind.CREATE_LAYER, layerName = "Hero Body", layerRole = "LINE_ART", operationId = "tc3_create"),
                    ArtistNativeToolCall(tool = ArtistNativeToolKind.DRAW_ELEMENTS, layerName = "Hero Body", frameIndex = 0, operationId = "tc3_f0", elements = heroStrokeSpecs(0.45f, 0.50f, "FV1")),
                    ArtistNativeToolCall(tool = ArtistNativeToolKind.DRAW_ELEMENTS, layerName = "Hero Body", frameIndex = 1, operationId = "tc3_f1", elements = heroStrokeSpecs(0.55f, 0.50f, "FV2")),
                ),
                completedFrames = listOf(0, 1),
                frameComplete = true,
                stageComplete = true,
                taskFinished = true,
                modelLabel = "VisionFail-v1",
            )
            override suspend fun reviewRenderedArtwork(
                objective: String,
                frameIndices: List<Int>,
                componentIds: List<String>,
                renderedBitmap: Bitmap,
                projectRevision: Long,
                geometrySummary: String,
            ): VisionInspectionRecord? = null
        }

        val p3 = seedProject("proj_test_c3")
        val (s3, sp3) = AiAnimationDirector.initializeSession("2 frame waving hero", p3, 1L, failingVisionProvider.planArtwork("", "", null), memDir)
        AiArtistRuntime.activeDirectorSession = s3
        stateFlow.value = stateFlow.value.copy(
            project = sp3,
            currentFrameIndex = 0,
            activeLayerIndex = 0,
            revision = 1,
            aiArtistState = stateFlow.value.aiArtistState.copy(isActive = true, isRunning = true, runMode = AiArtistRunMode.AUTO, task = s3.task),
        )
        invokeProductionLoop(failingVisionProvider, memDir)

        assertEquals("DETERMINISTIC_GEOMETRY", AiArtistRuntime.lastVisualReviewSource)
        assertEquals(0, AiArtistRuntime.postDrawingVisionReviewsCount)
        assertFalse(AiArtistRuntime.activeDirectorSession?.visualReviewCompleted == true)
    }

    @Test
    fun testD_userIntervention_midFlightRevisionChange_preservesUserEdit() = runTest {
        val memDir = File(app.filesDir, "ai_artist_memory")
        val heroLayer = LayerData(
            id = "hero_existing",
            name = "Hero Body",
            frames = List(2) { FrameData() },
        )
        val project = ProjectData(
            id = "proj_test_d",
            title = "Test D User Intervention",
            frameCount = 2,
            fps = 12,
            layers = listOf(
                LayerData(id = "bg", name = "Background", isBackgroundFill = true, frames = List(2) { FrameData() }),
                heroLayer,
            ),
        )
        val stateFlow = uiStateFlow()
        val userManualStroke = StrokeElement(
            id = "user_manual_midflight_stroke",
            points = listOf(NormalizedPoint(0.15f, 0.25f), NormalizedPoint(0.35f, 0.25f)),
            colorArgb = 0xFF22C55E,
            creationSource = "user",
        )

        val provider = object : AiArtistProvider {
            override val capabilities = testCapabilities(supportsVision = false)
            override suspend fun planArtwork(userRequest: String, studioSnapshot: String, currentCanvasBitmap: Bitmap?): ArtistPlanResponse =
                ArtistPlanResponse(
                    mainObjective = "2 frame hero",
                    styleNotes = "Ink",
                    paletteHexes = listOf("#EF4444"),
                    completionCriteria = listOf("Both frames complete"),
                    summary = "2-frame hero",
                    stages = listOf(
                        ArtistStage(id = "comp_body", title = "Hero Body", layerRole = ArtistLayerRole.LINE_ART, targetLayerName = "Hero Body", goal = "Draw hero"),
                    ),
                )

            override suspend fun executeArtistStep(
                workingMemorySummary: String,
                studioSnapshot: String,
                canvasBitmap: Bitmap?,
                stageInstruction: String,
            ): ArtistStepResponse {
                // Simulate the user manually editing frame 0 while the AI call is in flight!
                val cur = stateFlow.value
                val curProj = cur.project!!
                val editedLayers = curProj.layers.map { l ->
                    if (l.id == heroLayer.id) {
                        val updatedFrames = l.frames.mapIndexed { idx, f ->
                            if (idx == 0) f.copy(elements = f.elements + userManualStroke) else f
                        }
                        l.copy(frames = updatedFrames)
                    } else l
                }
                stateFlow.value = cur.copy(
                    project = curProj.copy(layers = editedLayers),
                    revision = cur.revision + 1,
                )

                // AI returns stale drawing calls intending to modify frame 0 and finish
                return ArtistStepResponse(
                    observation = "Drawing hero based on stale snapshot",
                    critique = "",
                    detectedIssues = emptyList(),
                    correctionsNote = "",
                    decisionNote = "Attempt stale write",
                    toolCalls = listOf(
                        ArtistNativeToolCall(
                            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                            layerName = "Hero Body",
                            frameIndex = 0,
                            operationId = "testd_stale_f0",
                            elements = heroStrokeSpecs(0.50f, 0.50f, "StaleAI"),
                        ),
                    ),
                    completedFrames = listOf(0),
                    frameComplete = true,
                    stageComplete = true,
                    taskFinished = true,
                    modelLabel = "Test-Dir-v1",
                )
            }
        }

        val (initSession, sizedProj) = AiAnimationDirector.initializeSession(
            userRequest = "2 frame hero",
            project = project,
            projectRevision = 1L,
            modelPlan = provider.planArtwork("", "", null),
            memoryDir = memDir,
        )
        AiArtistRuntime.activeDirectorSession = initSession
        stateFlow.value = stateFlow.value.copy(
            isLoading = false,
            project = sizedProj,
            currentFrameIndex = 0,
            activeLayerIndex = 1,
            revision = 1,
            aiArtistState = stateFlow.value.aiArtistState.copy(
                isActive = true,
                isRunning = true,
                runMode = AiArtistRunMode.AUTO,
                task = initSession.task,
            ),
        )

        invokeProductionLoop(provider, memDir)

        val finalProj = vm.uiState.value.project!!
        val finalHero = finalProj.layers.first { it.id == heroLayer.id }
        val finalTask = vm.uiState.value.aiArtistState.task!!
        val finalSession = AiArtistRuntime.activeDirectorSession!!
        // User's manual stroke MUST be preserved untouched, and AI's stale strokes MUST NOT be written
        assertEquals(
            "Only the user's mid-flight stroke should exist on F1; AI stale write must be rejected",
            listOf(userManualStroke),
            finalHero.frames[0].elements,
        )
        assertEquals(DirectorCompletionStatus.BLOCKED, finalSession.overallStatus)
        assertEquals("STALE_REVISION", finalSession.lastError?.code)
        assertEquals(ArtistStageStatus.NEEDS_MANUAL_REVIEW, finalTask.stages.first().status)
        assertFalse("Stage must NOT complete after mid-flight user intervention", finalTask.isCompleted)
    }
}
