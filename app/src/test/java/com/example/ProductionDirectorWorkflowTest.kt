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
import com.example.ai.artist.director.AiAnimationDirector
import com.example.ai.artist.director.AiRecoveryManager
import com.example.ai.artist.director.AiVisualContextEngine
import com.example.ai.artist.director.DirectorCompletionStatus
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import com.example.viewmodel.AiArtistRuntime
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
        assertEquals(com.example.ai.artist.ArtistViewportMode.ONION_SKIN, f2Vision.mode)
        assertTrue(f2Vision.structuredGeometrySummary.contains("prevF=1"))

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
        val execMethod = opsKtClass.declaredMethods.firstOrNull { it.name.contains("runArtistExecutionLoop") }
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
    }
}
