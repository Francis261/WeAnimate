package com.example.engine

import com.example.data.model.ProjectData
import kotlin.math.hypot

enum class QcSeverity {
    INFO,
    WARNING,
    BLOCKER,
}

enum class QcCategory(val label: String) {
    FRAMING("Framing & Clipping"),
    SILHOUETTE("Silhouette"),
    ATTACHMENT("Prop Attachment"),
    MOTION("Motion & Timing"),
    ANNOTATION("Pinned Notes"),
    RIG("Skeleton & IK"),
}

data class QcFinding(
    val category: QcCategory,
    val severity: QcSeverity,
    val frameIndex: Int?,
    val message: String,
    val suggestedFix: String,
)

data class AnimationQcReport(
    val score: Int, // 0..100
    val passedGate: Boolean,
    val findings: List<QcFinding>,
    val activeAnnotationCount: Int,
    val motionIssueCount: Int,
    val rigErrorCount: Int,
)

/**
 * Animation-aware multi-pose QC evaluator and verification gate (M7 / Phase D2–D3).
 * Checks framing/clipping, silhouette readability, skeleton hierarchy/IK validity,
 * rigid prop integrity, motion discontinuities/foot slide, and unresolved pinned notes.
 */
object AnimationQcEngine {

    fun evaluateProject(
        project: ProjectData,
        focusFrameIndex: Int = 0,
        partIdToTrack: String? = null,
    ): AnimationQcReport {
        val findings = mutableListOf<QcFinding>()
        val fi = focusFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))

        // 1. Check canvas clipping & framing balance on the focus frame
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var visibleCount = 0

        project.layers.forEach { layer ->
            if (!layer.isVisible || !layer.isFrameInTrimRange(fi, project.frameCount)) return@forEach
            val frame = layer.frames.getOrNull(fi) ?: return@forEach
            val elements = CanvasRenderer.resolveDeformedElements(frame.elements, project.skeletons)
            elements.forEach { el ->
                if (el.isHidden || el.isEraser || el.points.isEmpty()) return@forEach
                visibleCount++
                el.points.forEach { pt ->
                    if (pt.x < minX) minX = pt.x
                    if (pt.y < minY) minY = pt.y
                    if (pt.x > maxX) maxX = pt.x
                    if (pt.y > maxY) maxY = pt.y
                }
            }
        }

        if (visibleCount == 0) {
            findings.add(
                QcFinding(
                    category = QcCategory.SILHOUETTE,
                    severity = QcSeverity.WARNING,
                    frameIndex = fi,
                    message = "Frame ${fi + 1} has no visible artwork.",
                    suggestedFix = "Add or unhide a layer with strokes on this frame.",
                )
            )
        } else {
            if (minX < 0.01f || minY < 0.01f || maxX > 0.99f || maxY > 0.99f) {
                findings.add(
                    QcFinding(
                        category = QcCategory.FRAMING,
                        severity = QcSeverity.WARNING,
                        frameIndex = fi,
                        message = "Artwork touches or clips past the frame edge on F${fi + 1}.",
                        suggestedFix = "Scale down or nudge elements inside the safe 2–98% canvas margin.",
                    )
                )
            }
            val span = maxOf(maxX - minX, maxY - minY)
            if (span < 0.12f) {
                findings.add(
                    QcFinding(
                        category = QcCategory.SILHOUETTE,
                        severity = QcSeverity.INFO,
                        frameIndex = fi,
                        message = "Subject silhouette is very small (${(span * 100).toInt()}% of canvas).",
                        suggestedFix = "Zoom/scale the subject for stronger silhouette readability.",
                    )
                )
            }
        }

        // 2. Check skeleton hierarchy, IK reachability, and rigid prop integrity
        var rigErrorCount = 0
        project.skeletons.forEach { sk ->
            val hCheck = SkeletonEngine.validateHierarchy(sk)
            if (!hCheck.isValid) {
                rigErrorCount += hCheck.errors.size
                hCheck.errors.forEach { err ->
                    findings.add(
                        QcFinding(
                            category = QcCategory.RIG,
                            severity = QcSeverity.BLOCKER,
                            frameIndex = null,
                            message = err,
                            suggestedFix = "Fix parent bone link or remove cycle in Rigging Workspace.",
                        )
                    )
                }
            }
            if (sk.ikTargets.any { it.enabled }) {
                val (_, reach) = SkeletonEngine.applyIkTargets(sk)
                reach.filter { !it.value }.keys.forEach { tid ->
                    val tName = sk.ikTargets.firstOrNull { it.id == tid }?.name ?: tid
                    findings.add(
                        QcFinding(
                            category = QcCategory.RIG,
                            severity = QcSeverity.WARNING,
                            frameIndex = fi,
                            message = "IK target \"$tName\" is out of reach (clamped).",
                            suggestedFix = "Move IK target closer to the limb root or increase bone length.",
                        )
                    )
                }
            }
            val boneIds = sk.bones.map { it.id }.toSet()
            sk.rigidAttachments.forEach { att ->
                if (att.boneId !in boneIds) {
                    rigErrorCount++
                    findings.add(
                        QcFinding(
                            category = QcCategory.ATTACHMENT,
                            severity = QcSeverity.BLOCKER,
                            frameIndex = null,
                            message = "Rigid prop \"${att.name}\" references missing bone \"${att.boneId}\".",
                            suggestedFix = "Rebind the prop to an active bone in the skeleton.",
                        )
                    )
                }
            }
        }

        // 3. Motion analysis across primary visible layer
        var motionIssueCount = 0
        val primaryLayer = project.layers.firstOrNull { it.isVisible && it.frames.any { f -> f.elements.isNotEmpty() } }
        if (primaryLayer != null && primaryLayer.frames.size >= 2) {
            val report = MotionAnalysisEngine.analyzeMotion(
                frames = primaryLayer.frames,
                partId = partIdToTrack,
                skeleton = project.skeletons.firstOrNull(),
                looping = true,
            )
            motionIssueCount = report.issues.size
            report.issues.take(5).forEach { mi ->
                findings.add(
                    QcFinding(
                        category = QcCategory.MOTION,
                        severity = if (mi.severity >= 0.75f) QcSeverity.WARNING else QcSeverity.INFO,
                        frameIndex = mi.frameIndex,
                        message = mi.detail,
                        suggestedFix = "Refine spacing or adjust breakdown pose on F${mi.frameIndex + 1}.",
                    )
                )
            }
        }

        // 4. Unresolved pinned annotations
        val activeNotes = project.annotations.filter { !it.isResolved }
        if (activeNotes.isNotEmpty()) {
            findings.add(
                QcFinding(
                    category = QcCategory.ANNOTATION,
                    severity = QcSeverity.INFO,
                    frameIndex = activeNotes.first().frameIndex,
                    message = "${activeNotes.size} unresolved pinned note(s) remain on this project.",
                    suggestedFix = "Address and mark notes resolved in the Pinned Notes sheet.",
                )
            )
        }

        val penalty = findings.sumOf {
            when (it.severity) {
                QcSeverity.BLOCKER -> 35
                QcSeverity.WARNING -> 12
                QcSeverity.INFO -> 4
            }
        }
        val score = (100 - penalty).coerceIn(0, 100)
        val hasBlockers = findings.any { it.severity == QcSeverity.BLOCKER }
        return AnimationQcReport(
            score = score,
            passedGate = !hasBlockers && score >= 60,
            findings = findings,
            activeAnnotationCount = activeNotes.size,
            motionIssueCount = motionIssueCount,
            rigErrorCount = rigErrorCount,
        )
    }

    /**
     * Checks edge-length invariance for a rigidly attached element before vs after deformation.
     * Useful for verifying shields/weapons/helmets never stretch or shear.
     */
    fun maxRigidEdgeDrift(
        restPoints: List<com.example.data.model.NormalizedPoint>,
        posedPoints: List<com.example.data.model.NormalizedPoint>,
    ): Float {
        if (restPoints.size < 2 || posedPoints.size != restPoints.size) return 0f
        var maxDrift = 0f
        for (i in 0 until restPoints.lastIndex) {
            val rLen = hypot(
                (restPoints[i + 1].x - restPoints[i].x).toDouble(),
                (restPoints[i + 1].y - restPoints[i].y).toDouble(),
            )
            val pLen = hypot(
                (posedPoints[i + 1].x - posedPoints[i].x).toDouble(),
                (posedPoints[i + 1].y - posedPoints[i].y).toDouble(),
            )
            val drift = kotlin.math.abs(pLen - rLen).toFloat()
            if (drift > maxDrift) maxDrift = drift
        }
        return maxDrift
    }
}
