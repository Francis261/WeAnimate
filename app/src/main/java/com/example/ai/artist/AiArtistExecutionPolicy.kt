package com.example.ai.artist

/**
 * Renewable execution policy (Part 9).
 *
 * A task runs in renewable batches. Ending a batch is NOT task completion and must not be
 * reported as a manual-review failure: the loop persists its state, records the batch and
 * starts the next one while work remains. The task only stops when it genuinely finishes or
 * hits a real blocking condition.
 */
object AiArtistExecutionPolicy {

    /** Model calls per renewable execution batch. */
    const val BATCH_SIZE = 12

    /** Hard safety ceiling on model calls for a single task. */
    const val MAX_TOTAL_CALLS = 240

    /** Consecutive batches without new artwork before the task is considered genuinely blocked. */
    const val MAX_NO_PROGRESS_BATCHES = 3

    /**
     * What the orchestrator should do next.
     */
    data class Decision(
        /** True when the loop should keep running. */
        val shouldContinue: Boolean,
        /** True when the current batch is exhausted and a new one should be started. */
        val shouldStartNewBatch: Boolean,
        /** Set when the task hit a genuine blocking condition. */
        val blockedReason: String = "",
        /** True when the blocking condition is real (not merely a batch boundary). */
        val isBlocked: Boolean = false,
    )

    /**
     * Evaluates the task against the renewable-execution rules.
     *
     * @param producedArtwork whether the batch that just finished produced new artwork.
     */
    fun evaluate(
        task: ArtistTaskState,
        producedArtwork: Boolean = true,
        batchSize: Int = BATCH_SIZE,
        maxTotalCalls: Int = task.maxTotalModelCalls,
    ): Decision {
        if (task.totalModelCalls >= maxTotalCalls) {
            return Decision(
                shouldContinue = false,
                shouldStartNewBatch = false,
                blockedReason = "Model-call safety ceiling ($maxTotalCalls) reached before all stages passed QC.",
                isBlocked = true,
            )
        }
        if (task.noProgressBatches >= MAX_NO_PROGRESS_BATCHES) {
            return Decision(
                shouldContinue = false,
                shouldStartNewBatch = false,
                blockedReason = "No new artwork was produced for $MAX_NO_PROGRESS_BATCHES consecutive batches.",
                isBlocked = true,
            )
        }
        if (task.batchCallCount >= batchSize) {
            return Decision(
                shouldContinue = true,
                shouldStartNewBatch = true,
            )
        }
        return Decision(shouldContinue = true, shouldStartNewBatch = false)
    }

    /**
     * Applies a batch boundary: records the finished batch and resets the per-batch counter.
     */
    fun startNextBatch(task: ArtistTaskState, batchSize: Int = BATCH_SIZE): ArtistTaskState =
        task.copy(
            executionBatch = task.executionBatch + 1,
            batchCallCount = 0,
            lastBatchCallCount = batchSize,
        )

    /**
     * Records the outcome of a finished batch, tracking consecutive no-progress batches.
     */
    fun recordBatchOutcome(task: ArtistTaskState, producedArtwork: Boolean): ArtistTaskState =
        task.copy(
            noProgressBatches = if (producedArtwork) 0 else task.noProgressBatches + 1,
        )
}