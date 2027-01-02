package com.example

import com.example.ai.artist.AiArtistWorkingMemory
import com.example.ai.artist.AiStageOverridePolicy
import com.example.ai.artist.AnimationTaskComponent
import com.example.ai.artist.AnimationTaskStatus
import com.example.ai.artist.ArtistStage
import com.example.ai.artist.ArtistStageStatus
import com.example.ai.artist.ArtistTaskState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiStageOverridePolicyTest {

    private fun sampleTask(): ArtistTaskState {
        val s1 = ArtistStage(
            id = "stage_table",
            title = "Table Surface",
            targetLayerName = "Table Surface",
            goal = "Solid tabletop under bouncing ball",
            status = ArtistStageStatus.NEEDS_MANUAL_REVIEW,
            attempts = 20,
            maxAttempts = 20,
            lastQcScore = 72,
            notes = "Manual review required (QC 72/100)",
        )
        val s2 = ArtistStage(
            id = "stage_ball",
            title = "Bouncing Ball",
            targetLayerName = "Ball",
            goal = "Animate arc and squash",
            status = ArtistStageStatus.PENDING,
        )
        return ArtistTaskState(
            originalRequest = "Animate ball bouncing on table",
            mainObjective = "Solid table with bouncing ball",
            stages = listOf(s1, s2),
            activeStageIndex = 0,
            lastKnownProgressPercent = 45,
            isPaused = true,
            lastError = "Retry limit reached",
            animationTasks = listOf(
                AnimationTaskComponent(
                    id = "stage_table",
                    title = "Table Surface",
                    layerId = "layer_table_old",
                    layerName = "Table Surface",
                    frameStart = 0,
                    frameEnd = 11,
                    status = AnimationTaskStatus.BLOCKED,
                    outstandingCorrections = listOf("Needs filled tabletop"),
                ),
                AnimationTaskComponent(
                    id = "stage_ball",
                    title = "Bouncing Ball",
                    layerId = "layer_ball",
                    layerName = "Ball",
                    frameStart = 0,
                    frameEnd = 11,
                    status = AnimationTaskStatus.NOT_STARTED,
                ),
            ),
        )
    }

    @Test
    fun acceptStage_marksCompletedAndAdvancesWithoutLosingProgress() {
        val res = AiStageOverridePolicy.acceptStage(sampleTask(), "stage_table")
        assertFalse(res.completedAllStages)
        assertEquals(ArtistStageStatus.COMPLETED, res.task.stages[0].status)
        assertTrue(res.task.stages[0].verified)
        assertTrue(res.task.stages[0].notes.contains("QC 72/100"))
        assertEquals(1, res.task.activeStageIndex)
        assertEquals(ArtistStageStatus.IN_PROGRESS, res.task.stages[1].status)
        assertEquals(AnimationTaskStatus.COMPLETED, res.task.animationTasks[0].status)
        assertTrue(res.task.lastError == null)
        assertFalse(res.task.isPaused)
        assertTrue(res.task.progressPercent >= 45)
        assertTrue(res.task.pendingUserNotes.any { it.contains("accepted stage", ignoreCase = true) })
    }

    @Test
    fun skipStage_onLastRemainingStage_finishesTaskCleanly() {
        val firstDone = AiStageOverridePolicy.acceptStage(sampleTask(), "stage_table").task
        val res = AiStageOverridePolicy.skipStage(firstDone, "stage_ball")
        assertTrue(res.completedAllStages)
        assertTrue(res.task.isCompleted)
        assertEquals(ArtistStageStatus.SKIPPED, res.task.stages[1].status)
        assertFalse(res.task.stages[1].verified)
        assertEquals(100, res.task.progressPercent)
    }

    @Test
    fun reassignStageLayer_updatesStageRegistryAndResetsAttempts() {
        val res = AiStageOverridePolicy.reassignStageLayer(
            task = sampleTask(),
            stageId = "stage_table",
            layerId = "layer_table_alt",
            layerName = "Table Surface Alt",
            layerOrderIndex = 2,
            projectFrameCount = 12,
        )
        assertFalse(res.completedAllStages)
        val stage = res.task.stages[0]
        assertEquals("Table Surface Alt", stage.targetLayerName)
        assertEquals(ArtistStageStatus.IN_PROGRESS, stage.status)
        assertEquals(0, stage.attempts)
        assertEquals(20, stage.maxAttempts)
        assertEquals("layer_table_alt", res.task.activeLayerId)
        assertEquals("layer_table_alt", res.task.layerRegistry["Table Surface Alt"])
        assertEquals("layer_table_alt", res.task.animationTasks[0].layerId)
        assertEquals(AnimationTaskStatus.IN_PROGRESS, res.task.animationTasks[0].status)
        assertTrue(res.task.lastError == null)
        assertFalse(res.task.isPaused)
    }

    @Test
    fun workingMemory_roundTripsLastQcScore() {
        val dir: File = createTempDirectory("ai_stage_qc_test").toFile()
        try {
            AiArtistWorkingMemory.save(dir, sampleTask())
            val loaded = AiArtistWorkingMemory.load(dir)
            assertEquals(72, loaded?.stages?.get(0)?.lastQcScore)
            assertEquals(null, loaded?.stages?.get(1)?.lastQcScore)
        } finally {
            dir.deleteRecursively()
        }
    }
}
