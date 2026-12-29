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
    GEOMETRY("Geometry & Paths"),
    PROPORTION("Character Proportions"),
    OVERLAP("Duplicates & Overlaps"),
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
    val targetElementIds: List<String> = emptyList(),
)

data class AnimationQcReport(
    val score: Int, // 0..100
    val passedGate: Boolean,
    val findings: List<QcFinding>,
    val activeAnnotationCount: Int,
    val motionIssueCount: Int,
    val rigErrorCount: Int,
    val technicalPassed: Boolean = passedGate,
    val artisticPassed: Boolean = passedGate,
    val invalidGeometryCount: Int = 0,
    val duplicateStrokeCount: Int = 0,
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

        var invalidGeometryCount = 0
        var duplicateStrokeCount = 0
        val outOfBoundsIds = mutableListOf<String>()
        val degenerateIds = mutableListOf<String>()
        val invalidIds = mutableListOf<String>()
        val duplicateIds = mutableListOf<String>()
        val seenSignatures = mutableSetOf<String>()
        val partBoxes = mutableMapOf<String, FloatArray>() // partId -> [minX, minY, maxX, maxY]

        project.layers.forEach { layer ->
            if (!layer.isVisible || !layer.isFrameInTrimRange(fi, project.frameCount)) return@forEach
            val frame = layer.frames.getOrNull(fi) ?: return@forEach
            val elements = CanvasRenderer.resolveDeformedElements(frame.elements, project.skeletons, fi)
            elements.forEach { el ->
                if (el.isHidden || el.isEraser) return@forEach
                if (el.points.isEmpty()) {
                    degenerateIds.add(el.id)
                    return@forEach
                }
                val hasBadCoord = el.points.any {
                    !it.x.isFinite() || !it.y.isFinite() || !it.pressure.isFinite() ||
                        (it.inHandleX != null && !it.inHandleX.isFinite()) ||
                        (it.inHandleY != null && !it.inHandleY.isFinite()) ||
                        (it.outHandleX != null && !it.outHandleX.isFinite()) ||
                        (it.outHandleY != null && !it.outHandleY.isFinite())
                }
                if (hasBadCoord || !el.opacity.isFinite() || !el.strokeWidthNorm.isFinite()) {
                    invalidGeometryCount++
                    invalidIds.add(el.id)
                    return@forEach
                }
                visibleCount++
                var eMinX = Float.POSITIVE_INFINITY
                var eMinY = Float.POSITIVE_INFINITY
                var eMaxX = Float.NEGATIVE_INFINITY
                var eMaxY = Float.NEGATIVE_INFINITY
                el.points.forEach { pt ->
                    if (pt.x < minX) minX = pt.x
                    if (pt.y < minY) minY = pt.y
                    if (pt.x > maxX) maxX = pt.x
                    if (pt.y > maxY) maxY = pt.y
                    if (pt.x < eMinX) eMinX = pt.x
                    if (pt.y < eMinY) eMinY = pt.y
                    if (pt.x > eMaxX) eMaxX = pt.x
                    if (pt.y > eMaxY) eMaxY = pt.y
                }
                if (eMinX < -0.05f || eMinY < -0.05f || eMaxX > 1.05f || eMaxY > 1.05f) {
                    outOfBoundsIds.add(el.id)
                }
                val isText = !el.textContent.isNullOrBlank()
                val eSpan = hypot((eMaxX - eMinX).toDouble(), (eMaxY - eMinY).toDouble()).toFloat()
                if (!isText && el.points.size >= 2 && eSpan < 0.001f) {
                    degenerateIds.add(el.id)
                }
                val sig = "${layer.id}|${el.colorArgb}|${el.brushStyle.name}|${el.points.size}|${(eMinX * 200).toInt()},${(eMinY * 200).toInt()},${(eMaxX * 200).toInt()},${(eMaxY * 200).toInt()}|${el.shapeKind?.name ?: "P"}|${el.shapeFilled}"
                if (!seenSignatures.add(sig)) {
                    duplicateStrokeCount++
                    duplicateIds.add(el.id)
                }
                val pKey = if (!el.characterId.isNullOrBlank() && !el.partId.isNullOrBlank()) {
                    "${el.characterId}:${el.partId}"
                } else null
                if (pKey != null && el.poseRole != com.example.data.model.AnimeConstructionGuideEngine.GUIDE_ROLE) {
                    val prev = partBoxes[pKey]
                    if (prev == null) {
                        partBoxes[pKey] = floatArrayOf(eMinX, eMinY, eMaxX, eMaxY)
                    } else {
                        prev[0] = minOf(prev[0], eMinX)
                        prev[1] = minOf(prev[1], eMinY)
                        prev[2] = maxOf(prev[2], eMaxX)
                        prev[3] = maxOf(prev[3], eMaxY)
                    }
                }
            }
        }

        if (invalidIds.isNotEmpty()) {
            findings.add(
                QcFinding(
                    category = QcCategory.GEOMETRY,
                    severity = QcSeverity.BLOCKER,
                    frameIndex = fi,
                    message = "${invalidIds.size} element(s) contain invalid NaN/Infinite coordinates or widths on F${fi + 1}.",
                    suggestedFix = "Remove or sanitize invalid elements before rendering or export.",
                    targetElementIds = invalidIds,
                )
            )
        }
        if (degenerateIds.isNotEmpty()) {
            findings.add(
                QcFinding(
                    category = QcCategory.GEOMETRY,
                    severity = QcSeverity.WARNING,
                    frameIndex = fi,
                    message = "${degenerateIds.size} broken/zero-length path(s) detected on F${fi + 1}.",
                    suggestedFix = "Delete degenerate elements or supply at least 2 distinct points.",
                    targetElementIds = degenerateIds,
                )
            )
        }
        if (outOfBoundsIds.isNotEmpty()) {
            findings.add(
                QcFinding(
                    category = QcCategory.FRAMING,
                    severity = QcSeverity.WARNING,
                    frameIndex = fi,
                    message = "${outOfBoundsIds.size} element(s) extend outside safe canvas bounds on F${fi + 1}.",
                    suggestedFix = "Reposition or scale out-of-canvas elements back inside 0..1.",
                    targetElementIds = outOfBoundsIds,
                )
            )
        }
        if (duplicateIds.size >= 2) {
            findings.add(
                QcFinding(
                    category = QcCategory.OVERLAP,
                    severity = QcSeverity.WARNING,
                    frameIndex = fi,
                    message = "${duplicateIds.size} excessive duplicate stroke(s) detected on F${fi + 1}.",
                    suggestedFix = "Delete redundant duplicate elements to keep artwork clean and lightweight.",
                    targetElementIds = duplicateIds,
                )
            )
        }

        // Cross-character / left-vs-right eye overlap sanity check
        val charIds = project.layers.flatMap { l ->
            l.frames.getOrNull(fi)?.elements?.mapNotNull { it.characterId?.takeIf { c -> c.isNotBlank() } } ?: emptyList()
        }.distinct()
        charIds.forEach { cid ->
            val lEye = partBoxes["$cid:eye_left"]
            val rEye = partBoxes["$cid:eye_right"]
            if (lEye != null && rEye != null) {
                val overlapX = minOf(lEye[2], rEye[2]) - maxOf(lEye[0], rEye[0])
                val overlapY = minOf(lEye[3], rEye[3]) - maxOf(lEye[1], rEye[1])
                if (overlapX > 0.004f && overlapY > 0.004f) {
                    findings.add(
                        QcFinding(
                            category = QcCategory.OVERLAP,
                            severity = QcSeverity.WARNING,
                            frameIndex = fi,
                            message = "Unintended overlap between eye_left and eye_right on character \"$cid\" (F${fi + 1}).",
                            suggestedFix = "Separate eye_left and eye_right horizontally around the facial centerline.",
                        )
                    )
                }
                val lCy = (lEye[1] + lEye[3]) * 0.5f
                val rCy = (rEye[1] + rEye[3]) * 0.5f
                if (kotlin.math.abs(lCy - rCy) > 0.025f) {
                    findings.add(
                        QcFinding(
                            category = QcCategory.PROPORTION,
                            severity = QcSeverity.WARNING,
                            frameIndex = fi,
                            message = "Vertical eye asymmetry (${"%.3f".format(kotlin.math.abs(lCy - rCy))}) on character \"$cid\" (F${fi + 1}).",
                            suggestedFix = "Align eye_left and eye_right along the facial eye construction line.",
                        )
                    )
                }
            }

            // Character palette consistency check against registered CharacterIdentity
            val identity = project.characters.firstOrNull { it.characterId == cid }
            if (identity != null) {
                fun hexToRgb(hex: String): Triple<Int, Int, Int>? {
                    val clean = hex.trim().removePrefix("#")
                    val rgb = clean.takeLast(6).toIntOrNull(16) ?: return null
                    return Triple((rgb shr 16) and 0xFF, (rgb shr 8) and 0xFF, rgb and 0xFF)
                }
                fun colorDist(argb: Long, hex: String): Int {
                    val target = hexToRgb(hex) ?: return 0
                    val r = ((argb shr 16) and 0xFFL).toInt()
                    val g = ((argb shr 8) and 0xFFL).toInt()
                    val b = (argb and 0xFFL).toInt()
                    val dr = r - target.first
                    val dg = g - target.second
                    val db = b - target.third
                    return kotlin.math.sqrt((dr * dr + dg * dg + db * db).toDouble()).toInt()
                }
                fun matchesPalette(argb: Long, pal: com.example.data.model.CharacterColorPalette): Boolean {
                    val dBase = colorDist(argb, pal.baseHex)
                    val dShad = colorDist(argb, pal.shadowHex)
                    val dHigh = colorDist(argb, pal.highlightHex)
                    return minOf(dBase, minOf(dShad, dHigh)) <= 95
                }
                val baseLayers = project.layers.filter {
                    it.isVisible &&
                        it.blendMode == com.example.data.model.LayerBlendMode.NORMAL &&
                        !it.name.contains("shade", true) &&
                        !it.name.contains("shadow", true) &&
                        !it.name.contains("highlight", true) &&
                        !it.name.contains("line", true)
                }
                val driftParts = mutableListOf<String>()
                baseLayers.forEach { layer ->
                    layer.frames.getOrNull(fi)?.elements.orEmpty().forEach { el ->
                        if (el.characterId != cid || el.isHidden || !el.shapeFilled) return@forEach
                        val fill = el.fillColorArgb ?: el.colorArgb
                        val p = el.partId?.lowercase() ?: return@forEach
                        val expectedPal = when {
                            p == "hair_bangs" || p == "hair_back" -> identity.hairPalette
                            p == "torso" || p == "coat_tail" -> identity.outfitPalette
                            else -> null
                        }
                        if (expectedPal != null && !matchesPalette(fill, expectedPal)) {
                            driftParts.add(p)
                        }
                    }
                }
                if (driftParts.isNotEmpty()) {
                    findings.add(
                        QcFinding(
                            category = QcCategory.PROPORTION,
                            severity = QcSeverity.WARNING,
                            frameIndex = fi,
                            message = "Palette drift on ${driftParts.distinct().joinToString(", ")} for \"${identity.name}\" (F${fi + 1}).",
                            suggestedFix = "Match base fills to ${identity.name}'s registered CharacterIdentity palette.",
                        )
                    )
                }

                // Shading & highlight completeness (only for detailed single-frame illustrations)
                val charEls = project.layers.filter { it.isVisible }.flatMap { l ->
                    l.frames.getOrNull(fi)?.elements.orEmpty().filter {
                        it.characterId == cid && !it.isHidden &&
                            it.poseRole != com.example.data.model.AnimeConstructionGuideEngine.GUIDE_ROLE
                    }
                }
                val hasShadeOrHigh = project.layers.any { l ->
                    l.isVisible && (
                        l.blendMode in setOf(com.example.data.model.LayerBlendMode.MULTIPLY, com.example.data.model.LayerBlendMode.SCREEN, com.example.data.model.LayerBlendMode.ADD) ||
                            l.name.contains("shade", true) ||
                            l.name.contains("shadow", true) ||
                            l.name.contains("highlight", true)
                        ) && (l.frames.getOrNull(fi)?.elements?.isNotEmpty() == true)
                }
                if (project.frameCount == 1 && charEls.size >= 10 && !hasShadeOrHigh) {
                    findings.add(
                        QcFinding(
                            category = QcCategory.SILHOUETTE,
                            severity = QcSeverity.INFO,
                            frameIndex = fi,
                            message = "Character \"${identity.name}\" has no visible shading or highlight pass on F${fi + 1}.",
                            suggestedFix = "Add a MULTIPLY cel-shadow pass and SCREEN/ADD rim-light highlight layer.",
                        )
                    )
                }
            }
        }

        // Cross-frame character proportion consistency check (height drift > 28%)
        if (project.frameCount >= 2 && charIds.isNotEmpty()) {
            charIds.forEach { cid ->
                val heights = mutableListOf<Float>()
                for (fIdx in 0 until project.frameCount) {
                    var cMinY = Float.POSITIVE_INFINITY
                    var cMaxY = Float.NEGATIVE_INFINITY
                    var found = false
                    project.layers.forEach { l ->
                        if (!l.isVisible) return@forEach
                        val fr = l.frames.getOrNull(fIdx) ?: return@forEach
                        fr.elements.forEach { el ->
                            if (el.characterId == cid && !el.isHidden && el.poseRole != com.example.data.model.AnimeConstructionGuideEngine.GUIDE_ROLE) {
                                el.points.forEach { pt ->
                                    if (pt.y.isFinite()) {
                                        found = true
                                        if (pt.y < cMinY) cMinY = pt.y
                                        if (pt.y > cMaxY) cMaxY = pt.y
                                    }
                                }
                            }
                        }
                    }
                    if (found && cMaxY > cMinY) heights.add(cMaxY - cMinY)
                }
                if (heights.size >= 2) {
                    val minH = heights.min()
                    val maxH = heights.max()
                    if (minH > 0.05f && (maxH - minH) / minH > 0.28f) {
                        findings.add(
                            QcFinding(
                                category = QcCategory.PROPORTION,
                                severity = QcSeverity.WARNING,
                                frameIndex = null,
                                message = "Character \"$cid\" height drifts ${(((maxH - minH) / minH) * 100).toInt()}% across frames.",
                                suggestedFix = "Keep head-to-body proportions consistent across all keyframes using the model sheet.",
                            )
                        )
                    }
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
        val technicalPassed = invalidGeometryCount == 0 && rigErrorCount == 0 &&
            findings.none { it.category == QcCategory.GEOMETRY && it.severity == QcSeverity.BLOCKER } &&
            findings.none { it.category == QcCategory.ATTACHMENT && it.severity == QcSeverity.BLOCKER }
        val artisticWarnings = findings.count {
            it.category in setOf(QcCategory.FRAMING, QcCategory.SILHOUETTE, QcCategory.OVERLAP, QcCategory.PROPORTION, QcCategory.MOTION) &&
                it.severity != QcSeverity.INFO
        }
        val artisticPassed = technicalPassed && artisticWarnings == 0 && score >= 70
        return AnimationQcReport(
            score = score,
            passedGate = !hasBlockers && score >= 60,
            findings = findings,
            activeAnnotationCount = activeNotes.size,
            motionIssueCount = motionIssueCount,
            rigErrorCount = rigErrorCount,
            technicalPassed = technicalPassed,
            artisticPassed = artisticPassed,
            invalidGeometryCount = invalidGeometryCount,
            duplicateStrokeCount = duplicateStrokeCount,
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
