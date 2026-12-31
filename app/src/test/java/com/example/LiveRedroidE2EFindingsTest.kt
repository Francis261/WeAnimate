package com.example

import com.example.ai.AiPermissionSettings
import com.example.ai.AiPermissionStore
import com.example.ai.AiProviderConfig
import com.example.ai.AiProviderModelEntry
import com.example.ai.AiProviderProtocol
import com.example.ai.AiProviderStore
import com.example.ai.AiRetryPolicy
import com.example.ai.AiSecretCipher
import com.example.ai.ExternalAiChatClient
import com.example.ai.artist.AiArtistExecutionPolicy
import com.example.ai.artist.AiArtistWorkingMemory
import com.example.ai.artist.AiQcGatePolicy
import com.example.ai.artist.AnimationTaskManager
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistStage
import com.example.ai.artist.ArtistStageStatus
import com.example.ai.artist.ArtistTaskState
import com.example.ai.formatFriendlyAiError
import com.example.ai.isMaxTokenStop
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import com.example.engine.AnimationQcReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.file.Files
import java.util.Base64

/**
 * Regression tests for the defects that only a real end-to-end run on a device exposed.
 *
 * Every case here was reproduced against a live OpenRouter endpoint (Redroid / Android 15),
 * so each assertion pins down behaviour that used to break a real production run.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiveRedroidE2EFindingsTest {

    private val testCipher = object : AiSecretCipher {
        override fun encrypt(plainText: String): String =
            "ENC:" + Base64.getEncoder().encodeToString(plainText.toByteArray(Charsets.UTF_8).reversedArray())

        override fun decrypt(cipherText: String): String {
            require(cipherText.startsWith("ENC:"))
            val decoded = Base64.getDecoder().decode(cipherText.removePrefix("ENC:"))
            return String(decoded.reversedArray(), Charsets.UTF_8)
        }
    }

    private fun newStore(): AiProviderStore {
        val dir = Files.createTempDirectory("weanimate-providers").toFile()
        return AiProviderStore(dir, testCipher)
    }

    // -------------------------------------------------------------------------------------
    // 1. Stage retry handling: a stage must never be retried past its attempt budget.
    //    Observed live: "attempts=18/3" while the stage stayed IN_PROGRESS forever.
    // -------------------------------------------------------------------------------------

    private fun stage(maxAttempts: Int = 3) = ArtistStage(
        title = "Background & Lighting",
        targetLayerName = "AI Background",
        goal = "Paint the sunset rooftop background",
        maxAttempts = maxAttempts,
    )

    private val cleanQc = AnimationQcReport(score = 92, passedGate = true, findings = emptyList(), activeAnnotationCount = 0, motionIssueCount = 0, rigErrorCount = 0)

    @Test
    fun stageRetryLimitBlocksEvenWhenQcPasses() {
        val decision = AiQcGatePolicy.evaluateStageGate(
            stage = stage(maxAttempts = 3),
            nextAttempts = 3,
            stageCompleteRequested = false,
            mutated = true,
            qcReport = cleanQc,
            qcDocumentRevision = 7L,
            currentDocumentRevision = 7L,
        )
        assertFalse("A stage past its attempt budget must not keep running", decision.canAdvance)
        assertTrue("The retry limit must require manual review", decision.requireManualReview)
        assertEquals(ArtistStageStatus.NEEDS_MANUAL_REVIEW, decision.nextStatus)
        assertTrue("The reason must name the retry limit", decision.reason.contains("retry limit", ignoreCase = true))
    }

    @Test
    fun stageBelowRetryLimitStillRevisesWithoutManualReview() {
        val decision = AiQcGatePolicy.evaluateStageGate(
            stage = stage(maxAttempts = 3),
            nextAttempts = 1,
            stageCompleteRequested = false,
            mutated = true,
            qcReport = cleanQc,
            qcDocumentRevision = 7L,
            currentDocumentRevision = 7L,
        )
        assertFalse(decision.canAdvance)
        assertFalse("Below the limit the agent may keep revising", decision.requireManualReview)
        assertEquals(ArtistStageStatus.IN_PROGRESS, decision.nextStatus)
    }

    @Test
    fun stageCompletionStillAdvancesBeforeTheRetryLimit() {
        val decision = AiQcGatePolicy.evaluateStageGate(
            stage = stage(maxAttempts = 3),
            nextAttempts = 1,
            stageCompleteRequested = true,
            mutated = true,
            qcReport = cleanQc,
            qcDocumentRevision = 7L,
            currentDocumentRevision = 7L,
        )
        assertTrue("A clean, reviewed stage must still advance", decision.canAdvance)
        assertEquals(ArtistStageStatus.COMPLETED, decision.nextStatus)
    }

    @Test
    fun productiveMultiStepDrawingDoesNotExhaustRetryBudget() {
        var attempts = 0
        val st = stage(maxAttempts = 3)
        repeat(6) {
            val productive = com.example.viewmodel.isProductiveInProgressStageStep(
                directorBlockedConflict = false,
                stageCompleteRequested = false,
                forceQualityUpgrade = false,
                elementsAddedCount = 1,
                hasGeneratedMedia = false,
                execErrorCount = 0,
                qcPassedGate = true,
                deterministicBlockingCount = 0,
            )
            assertTrue("Productive artwork step must not be counted as a failed retry", productive)
            val nextAttempts = if (productive) attempts else attempts + 1
            val decision = AiQcGatePolicy.evaluateStageGate(
                stage = st,
                nextAttempts = nextAttempts,
                stageCompleteRequested = false,
                mutated = true,
                qcReport = cleanQc,
                qcDocumentRevision = 1L,
                currentDocumentRevision = 1L,
            )
            assertFalse("Must stay IN_PROGRESS across 6 productive steps", decision.requireManualReview)
            assertEquals(ArtistStageStatus.IN_PROGRESS, decision.nextStatus)
            attempts = nextAttempts
        }
        assertEquals(0, attempts)

        // Any failed, empty, blocked, or forced-upgrade step MUST consume retry budget.
        assertFalse(
            com.example.viewmodel.isProductiveInProgressStageStep(
                directorBlockedConflict = false,
                stageCompleteRequested = false,
                forceQualityUpgrade = false,
                elementsAddedCount = 0,
                hasGeneratedMedia = false,
                execErrorCount = 0,
                qcPassedGate = true,
                deterministicBlockingCount = 0,
            ),
        )
        assertFalse(
            com.example.viewmodel.isProductiveInProgressStageStep(
                directorBlockedConflict = false,
                stageCompleteRequested = false,
                forceQualityUpgrade = false,
                elementsAddedCount = 1,
                hasGeneratedMedia = false,
                execErrorCount = 1,
                qcPassedGate = true,
                deterministicBlockingCount = 0,
            ),
        )
        assertFalse(
            com.example.viewmodel.isProductiveInProgressStageStep(
                directorBlockedConflict = false,
                stageCompleteRequested = false,
                forceQualityUpgrade = false,
                elementsAddedCount = 1,
                hasGeneratedMedia = false,
                execErrorCount = 0,
                qcPassedGate = false,
                deterministicBlockingCount = 0,
            ),
        )
        assertFalse(
            com.example.viewmodel.isProductiveInProgressStageStep(
                directorBlockedConflict = false,
                stageCompleteRequested = false,
                forceQualityUpgrade = false,
                elementsAddedCount = 1,
                hasGeneratedMedia = false,
                execErrorCount = 0,
                qcPassedGate = true,
                deterministicBlockingCount = 1,
            ),
        )
        assertFalse(
            com.example.viewmodel.isProductiveInProgressStageStep(
                directorBlockedConflict = false,
                stageCompleteRequested = true,
                forceQualityUpgrade = false,
                elementsAddedCount = 1,
                hasGeneratedMedia = false,
                execErrorCount = 0,
                qcPassedGate = true,
                deterministicBlockingCount = 0,
            ),
        )
    }

    @Test
    fun stageSetupSequenceWithBackgroundAndLayerPropsDoesNotHaltAtStepFour() {
        val st = stage(maxAttempts = 3)
        val highQc = AnimationQcReport(
            score = 96,
            passedGate = true,
            findings = emptyList(),
            activeAnnotationCount = 0,
            motionIssueCount = 0,
            rigErrorCount = 0,
        )
        data class StepSpec(
            val tool: ArtistNativeToolKind,
            val mutated: Boolean,
            val elementsAdded: Int = 0,
            val hasPendingReview: Boolean = false,
            val stageComplete: Boolean = false,
        )
        val steps = listOf(
            StepSpec(ArtistNativeToolKind.CREATE_LAYER, mutated = true),
            StepSpec(ArtistNativeToolKind.SET_LAYER_PROPS, mutated = true),
            StepSpec(ArtistNativeToolKind.SET_BACKGROUND, mutated = true),
            StepSpec(ArtistNativeToolKind.DRAW_ELEMENTS, mutated = true, elementsAdded = 4),
            StepSpec(ArtistNativeToolKind.DRAW_ELEMENTS, mutated = true, elementsAdded = 4),
            StepSpec(ArtistNativeToolKind.INSPECT_CANVAS, mutated = false, hasPendingReview = true, stageComplete = true),
        )
        var attempts = 0
        steps.forEachIndexed { idx, spec ->
            val productiveMutation = com.example.viewmodel.hasProductiveNonDestructiveMutation(
                mutated = spec.mutated,
                toolCalls = listOf(ArtistNativeToolCall(tool = spec.tool)),
            )
            val productive = com.example.viewmodel.isProductiveInProgressStageStep(
                directorBlockedConflict = false,
                stageCompleteRequested = spec.stageComplete && !spec.hasPendingReview,
                forceQualityUpgrade = false,
                elementsAddedCount = spec.elementsAdded,
                hasGeneratedMedia = false,
                execErrorCount = 0,
                qcPassedGate = highQc.passedGate,
                deterministicBlockingCount = 0,
                hasProductiveProjectMutation = productiveMutation,
                hasPendingReview = spec.hasPendingReview,
            )
            assertTrue("Step ${idx + 1} (${spec.tool}) must count as forward progress", productive)
            val nextAttempts = if (productive) attempts else attempts + 1
            val decision = AiQcGatePolicy.evaluateStageGate(
                stage = st,
                nextAttempts = nextAttempts,
                stageCompleteRequested = spec.stageComplete && !spec.hasPendingReview,
                mutated = spec.mutated,
                qcReport = highQc,
                qcDocumentRevision = idx.toLong() + 1L,
                currentDocumentRevision = idx.toLong() + 1L,
            )
            assertFalse("Step ${idx + 1} must not pause for manual review", decision.requireManualReview)
            assertEquals(ArtistStageStatus.IN_PROGRESS, decision.nextStatus)
            attempts = nextAttempts
        }
        assertEquals(0, attempts)

        val finish = AiQcGatePolicy.evaluateStageGate(
            stage = st,
            nextAttempts = attempts + 1,
            stageCompleteRequested = true,
            mutated = true,
            qcReport = highQc,
            qcDocumentRevision = 7L,
            currentDocumentRevision = 7L,
        )
        assertTrue("Final stage completion must advance cleanly", finish.canAdvance)
        assertEquals(ArtistStageStatus.COMPLETED, finish.nextStatus)
    }

    @Test
    fun nonConstructiveMutationsAndRepeatedNoOpsStillConsumeRetryBudget() {
        val nonConstructive = listOf(
            ArtistNativeToolKind.CLEAR_LAYER,
            ArtistNativeToolKind.DELETE_LAYER,
            ArtistNativeToolKind.DELETE_ELEMENTS,
            ArtistNativeToolKind.UNDO_LAST_STEP,
            ArtistNativeToolKind.SELECT_LAYER,
            ArtistNativeToolKind.INSPECT_CANVAS,
            ArtistNativeToolKind.UPDATE_STAGE,
        )
        nonConstructive.forEach { kind ->
            assertFalse(
                "$kind must not bypass retry budget even when project changed",
                com.example.viewmodel.hasProductiveNonDestructiveMutation(
                    mutated = true,
                    toolCalls = listOf(ArtistNativeToolCall(tool = kind)),
                ),
            )
        }
        // Repeated identical SET_BACKGROUND is a no-op (mutated == false) and must consume retry budget.
        assertFalse(
            com.example.viewmodel.hasProductiveNonDestructiveMutation(
                mutated = false,
                toolCalls = listOf(ArtistNativeToolCall(tool = ArtistNativeToolKind.SET_BACKGROUND)),
            ),
        )
        val st = stage(maxAttempts = 3)
        var attempts = 0
        var lastDecision = AiQcGatePolicy.evaluateStageGate(st, 0, false, false, cleanQc, 1L, 1L)
        repeat(3) {
            val productive = com.example.viewmodel.isProductiveInProgressStageStep(
                directorBlockedConflict = false,
                stageCompleteRequested = false,
                forceQualityUpgrade = false,
                elementsAddedCount = 0,
                hasGeneratedMedia = false,
                execErrorCount = 0,
                qcPassedGate = true,
                deterministicBlockingCount = 0,
                hasProductiveProjectMutation = false,
            )
            assertFalse(productive)
            attempts += 1
            lastDecision = AiQcGatePolicy.evaluateStageGate(st, attempts, false, false, cleanQc, 1L, 1L)
        }
        assertTrue("3 repeated no-ops must still stop for manual review", lastDecision.requireManualReview)
        assertEquals(ArtistStageStatus.NEEDS_MANUAL_REVIEW, lastDecision.nextStatus)
    }

    @Test
    fun formatManualReviewSummary_doesNotDuplicatePrefix() {
        val alreadyPrefixed =
            "Manual review required: retry limit (3) reached while the stage was still incomplete (QC 96/100)."
        assertEquals(
            alreadyPrefixed,
            com.example.viewmodel.formatManualReviewSummary(alreadyPrefixed),
        )
        assertEquals(
            "Manual review required: Target layer missing.",
            com.example.viewmodel.formatManualReviewSummary("Target layer missing."),
        )
    }

    // -------------------------------------------------------------------------------------
    // 2. Provider errors: a refusal that cannot succeed must not be retried 10x, and it must
    //    not be misreported as "response reached the model output limit".
    //    Observed live: "Retrying plan 10/10" for an account with no credit.
    // -------------------------------------------------------------------------------------

    private val creditRefusal = IllegalStateException(
        "This request requires more credits, or fewer max_tokens. You requested up to 32768 tokens, " +
            "but can only afford 3114. To increase, visit https://openrouter.ai/settings/credits"
    )

    @Test
    fun creditRefusalIsNotRetried() {
        assertFalse(
            "A credit refusal cannot be fixed by repeating the same request",
            AiRetryPolicy.isRetryableAiError(creditRefusal),
        )
    }

    @Test
    fun malformedRequestIsNotRetried() {
        assertFalse(
            "HTTP 400 is a client error and must fail fast",
            AiRetryPolicy.isRetryableAiError(IllegalStateException("HTTP 400 from provider: invalid request")),
        )
    }

    @Test
    fun transientServerErrorsAreStillRetried() {
        assertTrue(
            "A 503 must still retry",
            AiRetryPolicy.isRetryableAiError(IllegalStateException("Provider temporarily unavailable (HTTP 503)")),
        )
        assertTrue(
            "A rate limit must still retry",
            AiRetryPolicy.isRetryableAiError(IllegalStateException("Rate limit or quota reached (HTTP 429)")),
        )
    }

    @Test
    fun creditRefusalIsNotReportedAsOutputLimitTruncation() {
        assertFalse("A credit refusal is not a truncated response", creditRefusal.isMaxTokenStop())
        val message = formatFriendlyAiError(creditRefusal)
        assertTrue(
            "The user must be told about the credit problem, got: $message",
            message.contains("credit", ignoreCase = true),
        )
        assertFalse(
            "The output-limit hint would send the user to the wrong fix, got: $message",
            message.contains("output limit", ignoreCase = true),
        )
    }

    @Test
    fun affordableTokenCeilingIsParsedFromProviderMessage() {
        assertEquals(
            3114,
            ExternalAiChatClient.extractAffordableTokenLimit(
                "This request requires more credits, or fewer max_tokens. You requested up to 32768 tokens, but can only afford 3114."
            ),
        )
        assertEquals(
            null,
            ExternalAiChatClient.extractAffordableTokenLimit("some unrelated failure"),
        )
    }

    @Test
    fun creditRefusalIsDetectedAsInsufficientCredit() {
        assertTrue(ExternalAiChatClient.isInsufficientCreditError(creditRefusal))
        assertFalse(ExternalAiChatClient.isInsufficientCreditError(IllegalStateException("HTTP 503 unavailable")))
    }

    // -------------------------------------------------------------------------------------
    // 3. Provider configuration: saving a provider must not silently drop the model the user
    //    just selected. Observed live: "Add Custom Provider" wiped the whole form on every
    //    recomposition, and saving reset the active model to the first one.
    // -------------------------------------------------------------------------------------

    @Test
    fun savingProviderKeepsTheSelectedActiveModel() {
        val store = newStore()
        val providerId = "custom_test_openrouter"
        val base = AiProviderConfig(
            id = providerId,
            name = "OpenRouter",
            protocol = AiProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://openrouter.ai/api/v1",
            isBuiltIn = false,
            requiresApiKey = true,
            supportsVision = true,
            models = listOf(
                AiProviderModelEntry("google/gemini-3.5-flash", supportsVision = true, maxOutputTokens = 32_768),
            ),
        )
        store.upsertProvider(base)
        store.saveApiKey(providerId, "sk-or-v1-test")

        // The user adds a model and picks it as the active one inside the editor.
        val withNewModel = base.copy(
            models = base.models + AiProviderModelEntry("nvidia/nemotron-3.5-super-vl:free", maxOutputTokens = 8_192),
        )
        store.selectActive(providerId, "nvidia/nemotron-3.5-super-vl:free")

        // Saving the provider must not revert the active model to the first entry.
        val after = store.upsertProvider(withNewModel)
        assertEquals(
            "Saving a provider must keep the model the user selected",
            "nvidia/nemotron-3.5-super-vl:free",
            after.activeModelId,
        )
        assertEquals(providerId, after.activeProviderId)
    }

    @Test
    fun activeModelFallsBackWhenTheSelectedModelNoLongerExists() {
        val store = newStore()
        val providerId = "custom_test_fallback"
        val base = AiProviderConfig(
            id = providerId,
            name = "OpenRouter",
            protocol = AiProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://openrouter.ai/api/v1",
            isBuiltIn = false,
            requiresApiKey = true,
            models = listOf(AiProviderModelEntry("model-a"), AiProviderModelEntry("model-b")),
        )
        store.upsertProvider(base)
        store.selectActive(providerId, "model-b")
        val after = store.upsertProvider(base.copy(models = listOf(AiProviderModelEntry("model-a"))))
        assertEquals("model-a", after.activeModelId)
    }

    // -------------------------------------------------------------------------------------
    // 9. Execution accounting: the call counters must survive every task copy, so the
    //    240-call ceiling and the no-progress guard are real.
    //    Observed live: the panel read "Calls 0/240" while a stage already sat at
    //    attempts=2 - the increment was overwritten by the very next publish.
    // -------------------------------------------------------------------------------------

    private fun accountedTask(
        calls: Int = 7,
        batchCalls: Int = 3,
        batch: Int = 1,
        noProgress: Int = 0,
    ) = ArtistTaskState(
        originalRequest = "sunset rooftop hero",
        mainObjective = "sunset rooftop hero",
        totalModelCalls = calls,
        batchCallCount = batchCalls,
        executionBatch = batch,
        noProgressBatches = noProgress,
    )

    private fun accountingProject(): ProjectData {
        val stroke = StrokeElement(
            points = listOf(NormalizedPoint(0.1f, 0.1f), NormalizedPoint(0.2f, 0.2f)),
            creationSource = "ai",
        )
        return ProjectData(
            id = "proj_accounting",
            title = "Accounting",
            frameCount = 4,
            fps = 12,
            layers = listOf(
                LayerData(
                    id = "bg",
                    name = "BG",
                    isBackgroundFill = true,
                    frames = List(4) { FrameData(elements = listOf(stroke)) },
                ),
            ),
        )
    }

    @Test
    fun artistAccounting_countersSurviveReconcileFrameWorkAndLayerRegistration() {
        val project = accountingProject()
        val layer = project.layers.first()
        val task = accountedTask()

        val (reconciled, _) = AnimationTaskManager.reconcile(task, project, 1L)
        assertEquals("Reconcile must not drop the call counter", 7, reconciled.totalModelCalls)
        assertEquals("Reconcile must not drop the per-batch counter", 3, reconciled.batchCallCount)
        assertEquals("Reconcile must not drop the batch index", 1, reconciled.executionBatch)

        val afterFrameWork = AnimationTaskManager.recordFrameWork(
            task = reconciled,
            layer = layer,
            frameIndices = listOf(0, 1),
            frameCount = project.frameCount,
        )
        assertEquals(7, afterFrameWork.totalModelCalls)
        assertEquals(3, afterFrameWork.batchCallCount)

        val afterRegister = AnimationTaskManager.registerLayer(
            task = afterFrameWork,
            layer = LayerData(id = "hero", name = "Hero", frames = List(4) { FrameData() }),
            orderIndex = 1,
            frameCount = project.frameCount,
            isNewlyCreated = true,
        )
        assertEquals("Layer registration must not drop the call counter", 7, afterRegister.totalModelCalls)
        assertEquals(3, afterRegister.batchCallCount)
    }

    @Test
    fun artistAccounting_persistedTaskRoundTripKeepsTheCounters() {
        val dir = Files.createTempDirectory("weanimate-accounting").toFile()
        val task = accountedTask(calls = 42, batchCalls = 9, batch = 3, noProgress = 1)

        AiArtistWorkingMemory.save(dir, task)
        val restored = AiArtistWorkingMemory.load(dir)

        assertTrue("The persisted task must be restored", restored != null)
        assertEquals("Restart must not reset the call counter", 42, restored!!.totalModelCalls)
        assertEquals("Restart must not reset the per-batch counter", 9, restored.batchCallCount)
        assertEquals("Restart must not reset the batch index", 3, restored.executionBatch)
        assertEquals("Restart must not reset the no-progress counter", 1, restored.noProgressBatches)
    }

    @Test
    fun aiPermissions_fullPermissionIsPersistedAndDefaultsToOff() {
        val dir = Files.createTempDirectory("weanimate-permissions").toFile()
        val store = AiPermissionStore(dir)
        assertFalse(
            "Destructive actions must require approval by default",
            store.load().autoApproveDestructiveActions,
        )
        store.save(AiPermissionSettings(autoApproveDestructiveActions = true))
        assertTrue(
            "Full permission must survive a restart",
            AiPermissionStore(dir).load().autoApproveDestructiveActions,
        )
        store.save(AiPermissionSettings(autoApproveDestructiveActions = false))
        assertFalse(
            "Revoking full permission must persist too",
            AiPermissionStore(dir).load().autoApproveDestructiveActions,
        )
    }

    @Test
    fun aiPermissions_summaryExplainsTheCurrentMode() {
        assertTrue(
            "The default mode must state that the AI asks first",
            AiPermissionSettings().summary.contains("asks"),
        )
        assertTrue(
            "Full permission must state that nothing is asked",
            AiPermissionSettings(autoApproveDestructiveActions = true).summary.contains("Full permission"),
        )
    }

    @Test
    fun artistAccounting_policyEnforcesTheCeilingAndRollsBatches() {
        val atCeiling = accountedTask(calls = 240, batchCalls = 5)
        val blocked = AiArtistExecutionPolicy.evaluate(atCeiling)
        assertTrue("The 240-call ceiling must block the task", blocked.isBlocked)
        assertTrue(
            "The block reason must name the ceiling: ${blocked.blockedReason}",
            blocked.blockedReason.contains("240"),
        )

        val inBatch = accountedTask(calls = 12, batchCalls = AiArtistExecutionPolicy.BATCH_SIZE)
        val rollOver = AiArtistExecutionPolicy.evaluate(inBatch)
        assertTrue("A full batch must roll over", rollOver.shouldStartNewBatch)
        assertFalse("A batch rollover is not a block", rollOver.isBlocked)

        val nextBatch = AiArtistExecutionPolicy.startNextBatch(inBatch)
        assertEquals("The batch index must advance", 2, nextBatch.executionBatch)
        assertEquals("The per-batch counter must reset", 0, nextBatch.batchCallCount)
        assertEquals("The total counter must survive a batch rollover", 12, nextBatch.totalModelCalls)

        val noProgress = AiArtistExecutionPolicy.recordBatchOutcome(nextBatch, producedArtwork = false)
        assertEquals("A batch without artwork must count as no-progress", 1, noProgress.noProgressBatches)
        assertEquals(
            "Producing artwork must reset the no-progress streak",
            0,
            AiArtistExecutionPolicy.recordBatchOutcome(noProgress, producedArtwork = true).noProgressBatches,
        )

        val stalled = accountedTask(calls = 40, noProgress = AiArtistExecutionPolicy.MAX_NO_PROGRESS_BATCHES)
        val stalledDecision = AiArtistExecutionPolicy.evaluate(stalled)
        assertTrue("Repeated no-progress must block the task", stalledDecision.isBlocked)
    }
}
