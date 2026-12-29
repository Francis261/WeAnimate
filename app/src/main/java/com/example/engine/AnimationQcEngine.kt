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

enum class QcRubricDimension(val label: String) {
    SILHOUETTE("Silhouette Readability"),
    FRAMING("Framing & Margin"),
    PROPORTIONS_RIG("Rig Hierarchy & Joints"),
    PROP_ATTACHMENT("Prop Attachment"),
    FOOT_CONTACT("Foot Contact Stability"),
    MOTION_ARCS("Motion Arcs & Spacing"),
    LOOP_SEAM("Loop Continuity"),
}

data class QcRubricItem(
    val dimension: QcRubricDimension,
    val severity: QcSeverity,
    val frameIndex: Int?,
    val confidence: Float, // 0..1 (1.0 = deterministic measurement)
    val evidence: String,
    val suggestedFix: String,
    val evaluated: Boolean = true,
)

/**
 * Animation-aware multi-pose QC evaluator and verification gate (M7 / P0.4 / P1.3).
 * Checks framing/clipping, silhouette readability, frame-evaluated skeleton hierarchy/IK validity,
 * rigid prop integrity, explicit planted-foot contact sliding, motion discontinuities,
 * loop seam continuity, and unresolved pinned notes.
 */
object AnimationQcEngine {

    fun evaluateProject(
        project: ProjectData,
        focusFrameIndex: Int = 0,
        partIdToTrack: String? = null,
    ): AnimationQcReport {
        val findings = mutableListOf<QcFinding>()
        val fi = focusFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))

        // 1. Check canvas clipping & framing balance on the focus frame (with frame-evaluated rigs!)
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var visibleCount = 0

        project.layers.forEach { layer ->
            if (!layer.isVisible || !layer.isFrameInTrimRange(fi, project.frameCount)) return@forEach
            val frame = layer.frames.getOrNull(fi) ?: return@forEach
            val elements = CanvasRenderer.resolveDeformedElements(frame.elements, project.skeletons, fi)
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

        // 2. Check skeleton hierarchy, frame-evaluated IK reachability, and rigid prop integrity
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
            val posedSk = SkeletonEngine.evaluateSkeletonAtFrame(sk, fi, applyActiveIk = false)
            if (posedSk.ikTargets.any { it.enabled }) {
                val (_, reach) = SkeletonEngine.applyIkTargets(posedSk)
                reach.filter { !it.value }.keys.forEach { tid ->
                    val tName = posedSk.ikTargets.firstOrNull { it.id == tid }?.name ?: tid
                    findings.add(
                        QcFinding(
                            category = QcCategory.RIG,
                            severity = QcSeverity.WARNING,
                            frameIndex = fi,
                            message = "IK target \"$tName\" is out of reach (clamped) on F${fi + 1}.",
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

        // 3. P0.4: Explicit planted-foot contact slide validation from clip metadata
        var motionIssueCount = 0
        val primaryLayer = project.layers.firstOrNull { it.isVisible && it.frames.any { f -> f.elements.isNotEmpty() } }
        val allFootContacts = project.animationClips.flatMap { clip ->
            clip.footContacts.map { fc -> clip to fc }
        }
        if (allFootContacts.isEmpty()) {
            findings.add(
                QcFinding(
                    category = QcCategory.MOTION,
                    severity = QcSeverity.INFO,
                    frameIndex = null,
                    message = "Foot contact check not evaluated: no foot-contact intervals configured.",
                    suggestedFix = "Add a Walk Cycle clip or define planted-foot contact intervals to validate foot slide.",
                )
            )
        } else {
            allFootContacts.forEach { (clip, interval) ->
                val startF = interval.startFrame.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
                val endF = interval.endFrame.coerceIn(startF, (project.frameCount - 1).coerceAtLeast(startF))
                val range = startF..endF
                val samples = mutableListOf<MotionSample>()
                val sk = project.skeletons.firstOrNull { it.id == clip.skeletonId } ?: project.skeletons.firstOrNull()

                if (sk != null && sk.bones.any { it.id.equals(interval.footId, ignoreCase = true) || it.name.equals(interval.footId, ignoreCase = true) }) {
                    val footBone = sk.bones.first { it.id.equals(interval.footId, ignoreCase = true) || it.name.equals(interval.footId, ignoreCase = true) }
                    var prevX: Float? = null
                    var prevY: Float? = null
                    for (f in range) {
                        val posed = SkeletonEngine.evaluateSkeletonAtFrame(sk, f)
                        val wp = SkeletonEngine.evaluateWorldPoses(posed)[footBone.id] ?: continue
                        val spacing = if (prevX != null && prevY != null) {
                            hypot((wp.endX - prevX).toDouble(), (wp.endY - prevY).toDouble()).toFloat()
                        } else 0f
                        samples.add(MotionSample(f, wp.endX, wp.endY, spacing))
                        prevX = wp.endX
                        prevY = wp.endY
                    }
                } else if (primaryLayer != null) {
                    samples.addAll(
                        MotionAnalysisEngine.samplePartMotionPath(primaryLayer.frames, interval.footId)
                            .filter { it.frameIndex in range }
                    )
                }

                if (samples.size >= 2) {
                    val anchor = samples.first()
                    var maxDrift = 0f
                    var worstFrame = anchor.frameIndex
                    samples.drop(1).forEach { s ->
                        val drift = hypot((s.x - anchor.x).toDouble(), (s.y - anchor.y).toDouble()).toFloat()
                        if (drift > maxDrift) {
                            maxDrift = drift
                            worstFrame = s.frameIndex
                        }
                    }
                    if (maxDrift > interval.toleranceNorm) {
                        motionIssueCount++
                        findings.add(
                            QcFinding(
                                category = QcCategory.MOTION,
                                severity = QcSeverity.BLOCKER,
                                frameIndex = worstFrame,
                                message = "Foot slide on \"${interval.footId}\" F${startF + 1}–F${endF + 1}: " +
                                    "drift ${"%.3f".format(maxDrift)} exceeds tolerance ${"%.3f".format(interval.toleranceNorm)}.",
                                suggestedFix = "Pin the planted foot IK target or adjust root motion and pose keys across F${startF + 1}–F${endF + 1}.",
                            )
                        )
                    }
                } else {
                    findings.add(
                        QcFinding(
                            category = QcCategory.MOTION,
                            severity = QcSeverity.INFO,
                            frameIndex = startF,
                            message = "Foot contact \"${interval.footId}\" (F${startF + 1}–F${endF + 1}) not evaluated: fewer than 2 samples found.",
                            suggestedFix = "Ensure bone or part \"${interval.footId}\" exists across the contact interval.",
                        )
                    )
                }
            }
        }

        // 4. General motion analysis across primary visible layer
        if (primaryLayer != null && primaryLayer.frames.size >= 2) {
            val report = MotionAnalysisEngine.analyzeMotion(
                frames = primaryLayer.frames,
                partId = partIdToTrack,
                skeleton = project.skeletons.firstOrNull()?.let { SkeletonEngine.evaluateSkeletonAtFrame(it, fi, false) },
                looping = true,
            )
            motionIssueCount += report.issues.size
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

        // 5. Unresolved pinned annotations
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
     * P1.3: Evidence-based animation inspection rubric mapping measurable checks to
     * confidence-tagged findings. Never claims objective anatomy judgment without measurement.
     */
    fun evaluateRubric(
        project: ProjectData,
        focusFrameIndex: Int = 0,
        partIdToTrack: String? = null,
    ): List<QcRubricItem> {
        val report = evaluateProject(project, focusFrameIndex, partIdToTrack)
        fun itemFor(dim: QcRubricDimension, cats: Set<QcCategory>, keyword: String? = null): QcRubricItem {
            val matching = report.findings.filter { f ->
                f.category in cats && (keyword == null || f.message.contains(keyword, ignoreCase = true))
            }
            val notEval = matching.any { it.message.contains("not evaluated", ignoreCase = true) }
            val worst = matching.maxByOrNull { it.severity.ordinal }
            return if (worst != null) {
                QcRubricItem(
                    dimension = dim,
                    severity = worst.severity,
                    frameIndex = worst.frameIndex,
                    confidence = if (notEval) 0.0f else 0.95f,
                    evidence = worst.message,
                    suggestedFix = worst.suggestedFix,
                    evaluated = !notEval,
                )
            } else {
                QcRubricItem(
                    dimension = dim,
                    severity = QcSeverity.INFO,
                    frameIndex = focusFrameIndex,
                    confidence = 0.9f,
                    evidence = "No deterministic issues measured on F${focusFrameIndex + 1}.",
                    suggestedFix = "Confirm visual feel via Silhouette / Motion Path / 2×2 Sheet previews.",
                    evaluated = true,
                )
            }
        }
        return listOf(
            itemFor(QcRubricDimension.SILHOUETTE, setOf(QcCategory.SILHOUETTE)),
            itemFor(QcRubricDimension.FRAMING, setOf(QcCategory.FRAMING)),
            itemFor(QcRubricDimension.PROPORTIONS_RIG, setOf(QcCategory.RIG)),
            itemFor(QcRubricDimension.PROP_ATTACHMENT, setOf(QcCategory.ATTACHMENT)),
            itemFor(QcRubricDimension.FOOT_CONTACT, setOf(QcCategory.MOTION), keyword = "foot"),
            itemFor(QcRubricDimension.MOTION_ARCS, setOf(QcCategory.MOTION), keyword = "jump"),
            itemFor(QcRubricDimension.LOOP_SEAM, setOf(QcCategory.MOTION), keyword = "seam"),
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
