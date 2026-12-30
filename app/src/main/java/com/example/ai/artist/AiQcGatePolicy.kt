package com.example.ai.artist

import com.example.engine.AnimationQcReport
import com.example.engine.QcSeverity

data class QcGateDecision(
    val canAdvance: Boolean,
    val nextStatus: ArtistStageStatus,
    val requireManualReview: Boolean,
    val reason: String,
    val qcIsFresh: Boolean,
)

/**
 * P0.5: Unbypassable QC stage gate policy.
 *
 * Guarantees:
 * - Unresolved [QcSeverity.BLOCKER] findings ALWAYS block stage advancement, regardless of attempt count.
 * - Exhausting `maxAttempts` with blockers or failing QC transitions to [ArtistStageStatus.NEEDS_MANUAL_REVIEW]
 *   instead of silently approving the stage.
 * - Stale QC results computed against an older document revision cannot approve newer edits.
 */
object AiQcGatePolicy {

    fun evaluateStageGate(
        stage: ArtistStage,
        nextAttempts: Int,
        stageCompleteRequested: Boolean,
        mutated: Boolean,
        qcReport: AnimationQcReport,
        qcDocumentRevision: Long,
        currentDocumentRevision: Long,
    ): QcGateDecision {
        val blockers = qcReport.findings.filter { it.severity == QcSeverity.BLOCKER }
        val qcIsFresh = qcDocumentRevision == currentDocumentRevision

        if (!qcIsFresh) {
            val exhausted = nextAttempts >= stage.maxAttempts
            return QcGateDecision(
                canAdvance = false,
                nextStatus = if (exhausted) ArtistStageStatus.NEEDS_MANUAL_REVIEW else ArtistStageStatus.NEEDS_REVISION,
                requireManualReview = exhausted,
                reason = "Stale QC result (rev $qcDocumentRevision != current rev $currentDocumentRevision); fresh QC required.",
                qcIsFresh = false,
            )
        }

        if (blockers.isNotEmpty()) {
            val exhausted = nextAttempts >= stage.maxAttempts
            val first = blockers.first()
            return QcGateDecision(
                canAdvance = false,
                nextStatus = if (exhausted) ArtistStageStatus.NEEDS_MANUAL_REVIEW else ArtistStageStatus.NEEDS_REVISION,
                requireManualReview = exhausted,
                reason = if (exhausted) {
                    "Manual review required: retry limit (${stage.maxAttempts}) reached with ${blockers.size} blocker(s) — ${first.message}"
                } else {
                    "Blocked by ${blockers.size} QC blocker(s): ${first.message}"
                },
                qcIsFresh = true,
            )
        }

        if (stageCompleteRequested && qcReport.passedGate && (mutated || stage.verified || nextAttempts >= 1)) {
            return QcGateDecision(
                canAdvance = true,
                nextStatus = ArtistStageStatus.COMPLETED,
                requireManualReview = false,
                reason = "Passed fresh QC gate (${qcReport.score}/100, rev $currentDocumentRevision).",
                qcIsFresh = true,
            )
        }

        val exhausted = nextAttempts >= stage.maxAttempts
        if (exhausted && !qcReport.passedGate) {
            return QcGateDecision(
                canAdvance = false,
                nextStatus = ArtistStageStatus.NEEDS_MANUAL_REVIEW,
                requireManualReview = true,
                reason = "Manual review required: retry limit reached with QC score ${qcReport.score}/100 (below gate).",
                qcIsFresh = true,
            )
        }

        // The retry limit is a hard ceiling regardless of the QC score: a stage that cannot
        // advance must not be retried forever just because the document itself looks clean.
        if (exhausted) {
            return QcGateDecision(
                canAdvance = false,
                nextStatus = ArtistStageStatus.NEEDS_MANUAL_REVIEW,
                requireManualReview = true,
                reason = "Manual review required: retry limit (${stage.maxAttempts}) reached while the stage was still incomplete " +
                    "(QC ${qcReport.score}/100).",
                qcIsFresh = true,
            )
        }

        return QcGateDecision(
            canAdvance = false,
            nextStatus = if (qcReport.passedGate) ArtistStageStatus.IN_PROGRESS else ArtistStageStatus.NEEDS_REVISION,
            requireManualReview = false,
            reason = if (qcReport.passedGate) {
                "Stage still in progress (QC ${qcReport.score}/100)."
            } else {
                "QC score ${qcReport.score}/100 below gate; revision required."
            },
            qcIsFresh = true,
        )
    }

    /**
     * Prevents the agent from marking an entire task completed while any stage is blocked
     * or awaiting manual review, or while any QC blocker exists.
     */
    fun canFinalizeTask(
        stages: List<ArtistStage>,
        qcReport: AnimationQcReport,
        qcDocumentRevision: Long,
        currentDocumentRevision: Long,
    ): Boolean {
        if (qcDocumentRevision != currentDocumentRevision) return false
        if (qcReport.findings.any { it.severity == QcSeverity.BLOCKER }) return false
        if (!qcReport.passedGate) return false
        return stages.all {
            it.status == ArtistStageStatus.COMPLETED || it.status == ArtistStageStatus.SKIPPED
        }
    }
}
