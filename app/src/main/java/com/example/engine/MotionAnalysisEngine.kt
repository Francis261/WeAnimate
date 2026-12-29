package com.example.engine

import com.example.data.model.AnimationClip
import com.example.data.model.BonePoseKeyframe
import com.example.data.model.BoneTransform
import com.example.data.model.ClipActionType
import com.example.data.model.ClipEventMarker
import com.example.data.model.FootContactInterval
import com.example.data.model.FrameData
import com.example.data.model.KeyframeEasing
import com.example.data.model.ProjectData
import com.example.data.model.SkeletonData
import kotlin.math.abs
import kotlin.math.hypot

data class MotionSample(
    val frameIndex: Int,
    val x: Float,
    val y: Float,
    val spacingFromPrev: Float,
)

enum class MotionIssueKind {
    FOOT_SLIDE,
    POSITION_JUMP,
    SCALE_JUMP,
    ROTATION_DISCONTINUITY,
    BROKEN_LOOP_SEAM,
    UNREACHABLE_IK,
    EXCESSIVE_SPACING_CHANGE,
}

data class MotionIssue(
    val kind: MotionIssueKind,
    val frameIndex: Int,
    val detail: String,
    val severity: Float = 0.5f, // 0..1
)

data class MotionAnalysisReport(
    val samples: List<MotionSample>,
    val issues: List<MotionIssue>,
    val loopSeamDistance: Float,
) {
    val isClean: Boolean get() = issues.isEmpty()
}

/**
 * Animation analysis and reusable clip helper (M6 / Phase C2–C3):
 * - Samples motion paths and spacing deltas for semantic parts
 * - Detects foot sliding during planted contact intervals
 * - Flags sudden position/scale/rotation jumps, excessive spacing changes,
 *   broken loop seams, and unreachable IK targets.
 */
object MotionAnalysisEngine {

    /**
     * Samples the centroid trajectory of a semantic [partId] across frames on a layer.
     */
    fun samplePartMotionPath(
        frames: List<FrameData>,
        partId: String,
    ): List<MotionSample> {
        val samples = mutableListOf<MotionSample>()
        var prevX: Float? = null
        var prevY: Float? = null
        frames.forEachIndexed { fIdx, frame ->
            val el = frame.elements.firstOrNull {
                it.partId.equals(partId, ignoreCase = true) ||
                    it.label.equals(partId, ignoreCase = true)
            } ?: return@forEachIndexed
            if (el.points.isEmpty()) return@forEachIndexed
            val cx = el.points.map { it.x }.average().toFloat()
            val cy = el.points.map { it.y }.average().toFloat()
            val spacing = if (prevX != null && prevY != null) {
                hypot((cx - prevX).toDouble(), (cy - prevY).toDouble()).toFloat()
            } else 0f
            samples.add(MotionSample(fIdx, cx, cy, spacing))
            prevX = cx
            prevY = cy
        }
        return samples
    }

    /**
     * Checks planted-foot contact stability during [contactFrameRange].
     * Flags any frame where the foot drifts beyond [slideToleranceNorm].
     */
    fun detectFootSlide(
        samples: List<MotionSample>,
        contactFrameRange: IntRange,
        slideToleranceNorm: Float = 0.015f,
    ): List<MotionIssue> {
        val contactSamples = samples.filter { it.frameIndex in contactFrameRange }
        if (contactSamples.size < 2) return emptyList()
        val anchor = contactSamples.first()
        return contactSamples.drop(1).mapNotNull { s ->
            val drift = hypot((s.x - anchor.x).toDouble(), (s.y - anchor.y).toDouble()).toFloat()
            if (drift > slideToleranceNorm) {
                MotionIssue(
                    kind = MotionIssueKind.FOOT_SLIDE,
                    frameIndex = s.frameIndex,
                    detail = "Planted foot drifted ${"%.3f".format(drift)} (tolerance ${"%.3f".format(slideToleranceNorm)})",
                    severity = (drift / (slideToleranceNorm * 4f)).coerceIn(0.3f, 1f),
                )
            } else null
        }
    }

    /**
     * Runs comprehensive motion diagnostics across a layer's frames and optional skeleton.
     */
    fun analyzeMotion(
        frames: List<FrameData>,
        partId: String? = null,
        plantedRange: IntRange? = null,
        skeleton: SkeletonData? = null,
        looping: Boolean = true,
    ): MotionAnalysisReport {
        val issues = mutableListOf<MotionIssue>()
        val samples = if (!partId.isNullOrBlank()) {
            samplePartMotionPath(frames, partId)
        } else {
            emptyList()
        }

        if (plantedRange != null && samples.isNotEmpty()) {
            issues.addAll(detectFootSlide(samples, plantedRange))
        }

        // Spacing & jump checks on motion samples
        for (i in 1 until samples.size) {
            val prev = samples[i - 1]
            val cur = samples[i]
            if (cur.spacingFromPrev > 0.22f) {
                issues.add(
                    MotionIssue(
                        kind = MotionIssueKind.POSITION_JUMP,
                        frameIndex = cur.frameIndex,
                        detail = "Large position jump (${"%.3f".format(cur.spacingFromPrev)}) from F${prev.frameIndex + 1}→F${cur.frameIndex + 1}",
                        severity = 0.85f,
                    )
                )
            } else if (i >= 2 && prev.spacingFromPrev > 0.005f) {
                val ratio = cur.spacingFromPrev / prev.spacingFromPrev
                if (ratio > 3.5f || (cur.spacingFromPrev > 0.02f && ratio < 0.2f)) {
                    issues.add(
                        MotionIssue(
                            kind = MotionIssueKind.EXCESSIVE_SPACING_CHANGE,
                            frameIndex = cur.frameIndex,
                            detail = "Abrupt spacing change (${"%.2f".format(ratio)}x) at F${cur.frameIndex + 1}",
                            severity = 0.55f,
                        )
                    )
                }
            }
        }

        // Layer transform discontinuities (scale / rotation)
        for (i in 1 until frames.size) {
            val a = frames[i - 1].transform
            val b = frames[i].transform
            val scaleJump = maxOf(abs(b.scale - a.scale), abs(b.scaleX - a.scaleX), abs(b.scaleY - a.scaleY))
            if (scaleJump > 0.45f) {
                issues.add(
                    MotionIssue(
                        kind = MotionIssueKind.SCALE_JUMP,
                        frameIndex = i,
                        detail = "Unintended scale jump (${"%.2f".format(scaleJump)}) at F${i + 1}",
                        severity = 0.7f,
                    )
                )
            }
            var rotDelta = (b.rotationDeg - a.rotationDeg) % 360f
            if (rotDelta > 180f) rotDelta -= 360f
            if (rotDelta < -180f) rotDelta += 360f
            if (abs(rotDelta) > 65f) {
                issues.add(
                    MotionIssue(
                        kind = MotionIssueKind.ROTATION_DISCONTINUITY,
                        frameIndex = i,
                        detail = "Rotation discontinuity (${"%.1f".format(rotDelta)}°) at F${i + 1}",
                        severity = 0.75f,
                    )
                )
            }
        }

        // Loop seam continuity
        var seamDist = 0f
        if (looping && samples.size >= 2) {
            val first = samples.first()
            val last = samples.last()
            seamDist = hypot((last.x - first.x).toDouble(), (last.y - first.y).toDouble()).toFloat()
            if (seamDist > 0.08f) {
                issues.add(
                    MotionIssue(
                        kind = MotionIssueKind.BROKEN_LOOP_SEAM,
                        frameIndex = last.frameIndex,
                        detail = "Loop seam gap ${"%.3f".format(seamDist)} between F${last.frameIndex + 1} and F${first.frameIndex + 1}",
                        severity = 0.8f,
                    )
                )
            }
        }

        // IK reachability check
        if (skeleton != null && skeleton.ikTargets.any { it.enabled }) {
            val (_, reachability) = SkeletonEngine.applyIkTargets(skeleton)
            reachability.forEach { (tid, ok) ->
                if (!ok) {
                    val name = skeleton.ikTargets.firstOrNull { it.id == tid }?.name ?: tid
                    issues.add(
                        MotionIssue(
                            kind = MotionIssueKind.UNREACHABLE_IK,
                            frameIndex = 0,
                            detail = "IK target \"$name\" is out of reach (clamped)",
                            severity = 0.65f,
                        )
                    )
                }
            }
        }

        return MotionAnalysisReport(samples = samples, issues = issues, loopSeamDistance = seamDist)
    }

    /**
     * Builds a canonical 24-frame looping walk-cycle clip scaffold at 12 FPS with
     * Contact, Down, Passing, and Up markers AND explicit planted-foot contact intervals
     * for both stride halves. Pair with [generateWalkCyclePoseKeyframes] when a rig exists.
     */
    fun createWalkCycleClip(
        name: String = "Walk Cycle",
        startFrame: Int = 0,
        frameCount: Int = 24,
        fps: Int = 12,
        skeletonId: String? = null,
        characterId: String? = null,
    ): AnimationClip {
        val dur = frameCount.coerceIn(8, 60)
        val q = dur / 4
        return AnimationClip(
            name = name,
            actionType = ClipActionType.WALK,
            startFrame = startFrame,
            endFrame = startFrame + dur - 1,
            fps = fps.coerceIn(4, 30),
            loop = true,
            keyFrameOffsets = listOf(0, dur / 2),
            breakdownOffsets = listOf(q, q * 3),
            skeletonId = skeletonId,
            characterId = characterId,
            events = listOf(
                ClipEventMarker(0, "L Contact", "CONTACT"),
                ClipEventMarker(dur / 8, "Down", "DOWN"),
                ClipEventMarker(q, "L Passing", "PASSING"),
                ClipEventMarker(q + dur / 8, "Up", "UP"),
                ClipEventMarker(dur / 2, "R Contact", "CONTACT"),
                ClipEventMarker(dur / 2 + dur / 8, "Down", "DOWN"),
                ClipEventMarker(q * 3, "R Passing", "PASSING"),
                ClipEventMarker(q * 3 + dur / 8, "Up", "UP"),
            ),
            footContacts = buildWalkCycleFootContacts(startFrame, dur),
        )
    }

    fun buildWalkCycleFootContacts(
        startFrame: Int = 0,
        frameCount: Int = 24,
        toleranceNorm: Float = 0.045f,
    ): List<FootContactInterval> {
        val dur = frameCount.coerceIn(8, 60)
        val half = dur / 2
        return listOf(
            FootContactInterval(
                footId = "l_foot",
                startFrame = startFrame,
                endFrame = (startFrame + half - 1).coerceAtLeast(startFrame),
                toleranceNorm = toleranceNorm,
            ),
            FootContactInterval(
                footId = "r_foot",
                startFrame = startFrame + half,
                endFrame = (startFrame + dur - 1).coerceAtLeast(startFrame + half),
                toleranceNorm = toleranceNorm,
            ),
        )
    }

    /**
     * P0.3: Generates actual looping walk-cycle [BonePoseKeyframe]s containing Contact,
     * Down, Passing, and Up poses for both legs, counter-swinging arms, hip/torso bobbing,
     * and an exact loop-closing final frame matching frame 0.
     */
    fun generateWalkCyclePoseKeyframes(
        skeleton: SkeletonData,
        startFrame: Int = 0,
        frameCount: Int = 24,
    ): List<BonePoseKeyframe> {
        if (skeleton.bones.isEmpty()) return emptyList()
        val dur = frameCount.coerceIn(8, 60)
        val byId = skeleton.bones.associateBy { it.id }

        fun findBoneId(vararg candidates: String): String? =
            candidates.firstNotNullOfOrNull { c ->
                byId.keys.firstOrNull { it.equals(c, ignoreCase = true) }
                    ?: skeleton.bones.firstOrNull { it.name.contains(c, ignoreCase = true) }?.id
            }

        val hipsId = findBoneId("root_hips", "hips", "root", "pelvis")
        val spineId = findBoneId("spine", "torso")
        val lThighId = findBoneId("l_thigh", "left thigh")
        val lShinId = findBoneId("l_shin", "left shin", "l_calf")
        val lFootId = findBoneId("l_foot", "left foot")
        val rThighId = findBoneId("r_thigh", "right thigh")
        val rShinId = findBoneId("r_shin", "right shin", "r_calf")
        val rFootId = findBoneId("r_foot", "right foot")
        val lArmId = findBoneId("l_upper_arm", "l arm", "left upper arm")
        val lForeId = findBoneId("l_forearm", "left forearm")
        val rArmId = findBoneId("r_upper_arm", "r arm", "right upper arm")
        val rForeId = findBoneId("r_forearm", "right forearm")

        val restPoses = SkeletonEngine.evaluateWorldPoses(skeleton, useRestPose = true)
        val lShinRest = lShinId?.let { restPoses[it] }
        val rShinRest = rShinId?.let { restPoses[it] }
        val lFootRest = lFootId?.let { restPoses[it] }
        val rFootRest = rFootId?.let { restPoses[it] }
        val canSolveLegIk = hipsId != null && lThighId != null && lShinId != null &&
            rThighId != null && rShinId != null && lShinRest != null && rShinRest != null

        val lIk = skeleton.ikTargets.firstOrNull { it.endBoneId == lShinId }
        val rIk = skeleton.ikTargets.firstOrNull { it.endBoneId == rShinId }
        val groundAnkleY = if (lShinRest != null && rShinRest != null) {
            maxOf(lShinRest.endY, rShinRest.endY) - 0.004f
        } else 0.78f

        data class PoseSpec(
            val offsetFrac: Float,
            val hipShiftX: Float,
            val hipBobY: Float,
            val spineLean: Float,
            val lLift: Float,
            val lSwingX: Float,
            val rLift: Float,
            val rSwingX: Float,
            val lArmD: Float,
            val rArmD: Float,
            // FK fallback values when rig does not expose full 2-bone leg chains
            val lThighFk: Float,
            val lShinFk: Float,
            val rThighFk: Float,
            val rShinFk: Float,
        )

        val poses = listOf(
            // L stance (0..0.5): left foot pinned on ground; right foot lifts & swings cleanly
            PoseSpec(0.000f,  0.000f,  0.000f, 4f, 0.000f,  0.000f, 0.000f,  0.000f, -26f,  26f,  18f,  6f, -18f, 16f), // L Contact
            PoseSpec(0.125f, -0.012f,  0.015f, 6f, 0.000f,  0.000f, 0.022f,  0.018f, -16f,  16f,  12f, 20f, -10f, 24f), // Down
            PoseSpec(0.250f, -0.020f,  0.002f, 3f, 0.000f,  0.000f, 0.052f,  0.008f,   0f,   0f,   0f,  8f,  10f, 38f), // L Passing
            PoseSpec(0.375f, -0.012f, -0.012f, 2f, 0.000f,  0.000f, 0.026f, -0.014f,  16f, -16f, -12f, 10f,  18f, 18f), // Up
            // R stance (0.5..1.0): right foot pinned on ground; left foot lifts & swings cleanly
            PoseSpec(0.500f,  0.000f,  0.000f, 4f, 0.000f,  0.000f, 0.000f,  0.000f,  26f, -26f, -18f, 16f,  18f,  6f), // R Contact
            PoseSpec(0.625f,  0.012f,  0.015f, 6f, 0.022f, -0.018f, 0.000f,  0.000f,  16f, -16f, -10f, 24f,  12f, 20f), // Down
            PoseSpec(0.750f,  0.020f,  0.002f, 3f, 0.052f, -0.008f, 0.000f,  0.000f,   0f,   0f,  10f, 38f,   0f,  8f), // R Passing
            PoseSpec(0.875f,  0.012f, -0.012f, 2f, 0.026f,  0.014f, 0.000f,  0.000f, -16f,  16f,  18f, 18f, -12f, 10f), // Up
            // Loop close == L Contact (exact match to frame 0; both feet on rest ground anchors)
            PoseSpec(1.000f,  0.000f,  0.000f, 4f, 0.000f,  0.000f, 0.000f,  0.000f, -26f,  26f,  18f,  6f, -18f, 16f),
        )

        fun applyLegIk(
            transforms: MutableMap<String, BoneTransform>,
            thighId: String,
            shinId: String,
            footId: String?,
            footRestWorldRot: Float?,
            targetX: Float,
            targetY: Float,
            poleX: Float?,
            poleY: Float?,
            bendClockwise: Boolean,
        ) {
            val tempBones = skeleton.bones.map { b ->
                transforms[b.id]?.let { b.copy(poseTransform = it) } ?: b
            }
            val posesNow = SkeletonEngine.evaluateWorldPoses(skeleton.copy(bones = tempBones), useRestPose = false)
            val thighBone = byId[thighId] ?: return
            val shinBone = byId[shinId] ?: return
            val thighPose = posesNow[thighId] ?: return
            val parentWorldRot = thighBone.parentBoneId?.let { posesNow[it]?.worldRotationDeg } ?: 0f
            val solved = SkeletonEngine.solveTwoBoneIk(
                rootX = thighPose.startX,
                rootY = thighPose.startY,
                parentWorldRotDeg = parentWorldRot,
                upperLength = thighBone.length,
                lowerLength = shinBone.length,
                targetX = targetX,
                targetY = targetY,
                bendClockwise = bendClockwise,
                upperMinDeg = thighBone.constraint.minRotationDeg,
                upperMaxDeg = thighBone.constraint.maxRotationDeg,
                lowerMinDeg = shinBone.constraint.minRotationDeg,
                lowerMaxDeg = shinBone.constraint.maxRotationDeg,
                poleX = poleX,
                poleY = poleY,
            )
            transforms[thighId] = thighBone.restTransform.copy(localRotationDeg = solved.upperLocalRotationDeg)
            transforms[shinId] = shinBone.restTransform.copy(localRotationDeg = solved.lowerLocalRotationDeg)
            if (footId != null && footRestWorldRot != null) {
                val footBone = byId[footId]
                if (footBone != null) {
                    val shinWorldRot = parentWorldRot + solved.upperLocalRotationDeg + solved.lowerLocalRotationDeg
                    val flatFootLocal = SkeletonEngine.wrapIntoConstraintRange(
                        footRestWorldRot - shinWorldRot,
                        footBone.constraint.minRotationDeg,
                        footBone.constraint.maxRotationDeg,
                    )
                    transforms[footId] = footBone.restTransform.copy(localRotationDeg = flatFootLocal)
                }
            }
        }

        fun buildTransforms(spec: PoseSpec): Map<String, BoneTransform> {
            val map = linkedMapOf<String, BoneTransform>()
            skeleton.bones.forEach { bone ->
                var tr = bone.restTransform
                when (bone.id) {
                    hipsId -> tr = tr.copy(
                        localX = tr.localX + spec.hipShiftX,
                        localY = tr.localY + spec.hipBobY,
                    )
                    spineId -> tr = tr.copy(
                        localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(
                            tr.localRotationDeg + spec.spineLean,
                            bone.constraint.minRotationDeg,
                            bone.constraint.maxRotationDeg,
                        )
                    )
                    lArmId -> tr = tr.copy(
                        localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(
                            tr.localRotationDeg + spec.lArmD,
                            bone.constraint.minRotationDeg,
                            bone.constraint.maxRotationDeg,
                        )
                    )
                    lForeId -> tr = tr.copy(
                        localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(
                            tr.localRotationDeg - 14f,
                            bone.constraint.minRotationDeg,
                            bone.constraint.maxRotationDeg,
                        )
                    )
                    rArmId -> tr = tr.copy(
                        localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(
                            tr.localRotationDeg - spec.rArmD,
                            bone.constraint.minRotationDeg,
                            bone.constraint.maxRotationDeg,
                        )
                    )
                    rForeId -> tr = tr.copy(
                        localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(
                            tr.localRotationDeg + 14f,
                            bone.constraint.minRotationDeg,
                            bone.constraint.maxRotationDeg,
                        )
                    )
                    lThighId -> if (!canSolveLegIk) tr = tr.copy(
                        localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(
                            tr.localRotationDeg + spec.lThighFk,
                            bone.constraint.minRotationDeg,
                            bone.constraint.maxRotationDeg,
                        )
                    )
                    lShinId -> if (!canSolveLegIk) tr = tr.copy(
                        localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(
                            tr.localRotationDeg + spec.lShinFk,
                            bone.constraint.minRotationDeg,
                            bone.constraint.maxRotationDeg,
                        )
                    )
                    rThighId -> if (!canSolveLegIk) tr = tr.copy(
                        localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(
                            tr.localRotationDeg - spec.rThighFk,
                            bone.constraint.minRotationDeg,
                            bone.constraint.maxRotationDeg,
                        )
                    )
                    rShinId -> if (!canSolveLegIk) tr = tr.copy(
                        localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(
                            tr.localRotationDeg - spec.rShinFk,
                            bone.constraint.minRotationDeg,
                            bone.constraint.maxRotationDeg,
                        )
                    )
                }
                map[bone.id] = tr
            }

            if (canSolveLegIk) {
                applyLegIk(
                    transforms = map,
                    thighId = lThighId,
                    shinId = lShinId,
                    footId = lFootId,
                    footRestWorldRot = lFootRest?.worldRotationDeg,
                    targetX = lShinRest.endX + spec.lSwingX,
                    targetY = groundAnkleY - spec.lLift,
                    poleX = lIk?.poleX?.plus(spec.hipShiftX),
                    poleY = lIk?.poleY?.plus(spec.hipBobY),
                    bendClockwise = lIk?.bendClockwise ?: true,
                )
                applyLegIk(
                    transforms = map,
                    thighId = rThighId,
                    shinId = rShinId,
                    footId = rFootId,
                    footRestWorldRot = rFootRest?.worldRotationDeg,
                    targetX = rShinRest.endX + spec.rSwingX,
                    targetY = groundAnkleY - spec.rLift,
                    poleX = rIk?.poleX?.plus(spec.hipShiftX),
                    poleY = rIk?.poleY?.plus(spec.hipBobY),
                    bendClockwise = rIk?.bendClockwise ?: false,
                )
            }
            return map
        }

        val keys = mutableListOf<BonePoseKeyframe>()
        val usedFrames = mutableSetOf<Int>()
        for (spec in poses) {
            val frameIdx = (startFrame + kotlin.math.round(spec.offsetFrac * (dur - 1)).toInt())
                .coerceIn(startFrame, startFrame + dur - 1)
            if (!usedFrames.add(frameIdx)) continue
            keys.add(
                BonePoseKeyframe(
                    frameIndex = frameIdx,
                    boneTransforms = buildTransforms(spec),
                    easing = KeyframeEasing.SMOOTH,
                )
            )
        }
        return keys.sortedBy { it.frameIndex }
    }

    /**
     * Helper checking whether a project's current active frame contains any unresolved notes.
     */
    fun activeAnnotationTexts(project: ProjectData, frameIndex: Int): List<String> =
        project.annotations
            .filter { !it.isResolved && (it.frameIndex == null || it.frameIndex == frameIndex) }
            .map { it.text }

    /** Canonical 7-beat anime fighting choreography arc. */
    enum class FightBeat(val label: String, val fraction: Float, val kind: String) {
        STANCE_OPEN("Stance", 0.00f, "KEY"),
        ANTICIPATION("Anticipation", 0.16f, "BREAKDOWN"),
        ATTACK("Attack", 0.34f, "KEY"),
        IMPACT("Impact", 0.48f, "IMPACT"),
        REACTION("Reaction", 0.64f, "KEY"),
        RECOVERY("Recovery", 0.82f, "BREAKDOWN"),
        STANCE_CLOSE("Stance Reset", 1.00f, "KEY"),
    }

    /**
     * Builds an [AnimationClip] with beat event markers for the full 7-beat combat exchange:
     * stance → anticipation → attack → impact → reaction → recovery → stance.
     */
    fun createFightSequenceClip(
        name: String = "Duel Exchange",
        startFrame: Int = 0,
        frameCount: Int = 14,
        fps: Int = 12,
        skeletonId: String? = null,
        characterId: String? = null,
    ): AnimationClip {
        val dur = frameCount.coerceAtLeast(7)
        val endFrame = startFrame + dur - 1
        val events = FightBeat.entries.map { beat ->
            ClipEventMarker(
                frameOffset = kotlin.math.round(beat.fraction * (dur - 1)).toInt().coerceIn(0, dur - 1),
                label = beat.label,
                kind = beat.kind,
            )
        }
        return AnimationClip(
            name = name.trim().ifBlank { "Duel Exchange" },
            actionType = ClipActionType.ATTACK,
            startFrame = startFrame.coerceAtLeast(0),
            endFrame = endFrame,
            fps = fps.coerceIn(1, 60),
            loop = true,
            keyFrameOffsets = events.filter { it.kind == "KEY" || it.kind == "IMPACT" }.map { it.frameOffset }.distinct(),
            breakdownOffsets = events.filter { it.kind == "BREAKDOWN" }.map { it.frameOffset }.distinct(),
            easing = KeyframeEasing.SMOOTH,
            skeletonId = skeletonId,
            characterId = characterId,
            events = events,
        )
    }

    private fun findSideBoneId(
        skeleton: SkeletonData,
        isRight: Boolean,
        vararg keywords: String,
    ): String? {
        val sidePrefix = if (isRight) "r" else "l"
        val sideWord = if (isRight) "right" else "left"
        return skeleton.bones.firstOrNull { bone ->
            val idLower = bone.id.lowercase()
            val nameLower = bone.name.lowercase()
            val matchesSide = idLower.startsWith("${sidePrefix}_") ||
                idLower.startsWith("${sideWord}_") ||
                nameLower.startsWith("$sidePrefix ") ||
                nameLower.startsWith("$sideWord ") ||
                Regex("\\b$sideWord\\b").containsMatchIn(nameLower)
            matchesSide && keywords.any { kw -> nameLower.contains(kw) || idLower.contains(kw) }
        }?.id
    }

    /**
     * Generates expressive pose keyframes across all 7 combat beats for either the
     * [isAttacker] = true fighter (coil → punch → kick follow-through → recover) or
     * [isAttacker] = false defender (guard → dodge/block → stagger recoil → brace → reset).
     * Fixes the bone-matching bug where `"L Upper Arm".contains("r", true)` matched both arms.
     */
    fun generateFightSequencePoseKeyframes(
        skeleton: SkeletonData,
        startFrame: Int = 0,
        frameCount: Int = 14,
        isAttacker: Boolean = true,
        facingDir: Float = 1f, // +1 faces right, -1 faces left
    ): List<BonePoseKeyframe> {
        val dur = frameCount.coerceAtLeast(7)
        val dir = if (facingDir >= 0f) 1f else -1f
        val hipsId = skeleton.bones.firstOrNull { it.name.contains("hip", true) || it.name.contains("root", true) }?.id
        val spineId = skeleton.bones.firstOrNull { it.name.contains("spine", true) || it.name.contains("torso", true) }?.id
        val headId = skeleton.bones.firstOrNull { it.name.contains("head", true) }?.id
        val rArmId = findSideBoneId(skeleton, isRight = true, "upper_arm", "upper arm", "shoulder", "bicep")
            ?: findSideBoneId(skeleton, isRight = true, "arm")
        val lArmId = findSideBoneId(skeleton, isRight = false, "upper_arm", "upper arm", "shoulder", "bicep")
            ?: findSideBoneId(skeleton, isRight = false, "arm")
        val rForearmId = findSideBoneId(skeleton, isRight = true, "forearm", "lower_arm", "lower arm", "elbow")
        val lForearmId = findSideBoneId(skeleton, isRight = false, "forearm", "lower_arm", "lower arm", "elbow")
        val rThighId = findSideBoneId(skeleton, isRight = true, "thigh", "upper_leg", "upper leg")
        val lThighId = findSideBoneId(skeleton, isRight = false, "thigh", "upper_leg", "upper leg")
        val rShinId = findSideBoneId(skeleton, isRight = true, "shin", "calf", "lower_leg", "lower leg", "knee")
        val lShinId = findSideBoneId(skeleton, isRight = false, "shin", "calf", "lower_leg", "lower leg", "knee")

        data class BeatPose(
            val beat: FightBeat,
            val hipDx: Float,
            val hipDy: Float,
            val spineDeg: Float,
            val headDeg: Float,
            val rArmDeg: Float,
            val lArmDeg: Float,
            val rForearmDeg: Float,
            val lForearmDeg: Float,
            val rThighDeg: Float,
            val lThighDeg: Float,
            val rShinDeg: Float,
            val lShinDeg: Float,
        )

        val arc = if (isAttacker) {
            listOf(
                // Ready guard → deep coil anticipation → snapping punch → high kick impact → follow-through → dodge-back recovery → stance
                BeatPose(FightBeat.STANCE_OPEN,   0.00f,  0.000f,   8f,  -4f,  -24f,  26f, -52f, -40f, -12f,  12f,  14f,  12f),
                BeatPose(FightBeat.ANTICIPATION, -0.04f,  0.022f, -18f,  10f, -108f,  48f, -68f, -55f, -22f,  18f,  28f,  16f),
                BeatPose(FightBeat.ATTACK,        0.09f,  0.010f,  28f, -12f,   76f, -38f,  -8f, -72f,  28f, -26f,  16f,  24f),
                BeatPose(FightBeat.IMPACT,        0.11f,  0.002f,  22f, -10f,   52f, -52f, -28f, -64f, -68f,  26f,  10f,  20f),
                BeatPose(FightBeat.REACTION,      0.07f,  0.016f,  14f,  -6f,   32f, -24f, -42f, -48f, -24f,  -8f,  36f,  18f),
                BeatPose(FightBeat.RECOVERY,      0.02f,  0.006f,  10f,  -4f,    4f,  10f, -48f, -42f,  -4f,   6f,  16f,  12f),
                BeatPose(FightBeat.STANCE_CLOSE,  0.00f,  0.000f,   8f,  -4f,  -24f,  26f, -52f, -40f, -12f,  12f,  14f,  12f),
            )
        } else {
            listOf(
                // Guard → ducking dodge → tight cross-block → stagger recoil → brace recovery → stance
                BeatPose(FightBeat.STANCE_OPEN,   0.00f,  0.000f,  -6f,   3f,   18f, -22f, -48f, -46f,  10f, -10f,  12f,  14f),
                BeatPose(FightBeat.ANTICIPATION,  0.01f,  0.032f, -18f,  12f,  -42f, -54f, -78f, -72f,  26f, -22f,  38f,  32f),
                BeatPose(FightBeat.ATTACK,        0.02f,  0.018f,   8f,  -6f,  -62f, -68f, -86f, -82f,  18f, -16f,  24f,  22f),
                BeatPose(FightBeat.IMPACT,        0.06f,  0.010f,  26f,  22f,   46f,  22f, -24f, -28f, -20f,  24f,  28f,  16f),
                BeatPose(FightBeat.REACTION,      0.09f,  0.024f,  32f,  26f,   64f,  38f, -18f, -22f, -28f,  30f,  34f,  22f),
                BeatPose(FightBeat.RECOVERY,      0.03f,  0.008f,  10f,   8f,   28f, -10f, -44f, -42f,  -6f,  12f,  16f,  14f),
                BeatPose(FightBeat.STANCE_CLOSE,  0.00f,  0.000f,  -6f,   3f,   18f, -22f, -48f, -46f,  10f, -10f,  12f,  14f),
            )
        }

        val usedFrames = mutableSetOf<Int>()
        return arc.mapNotNull { bp ->
            val fi = (startFrame + kotlin.math.round(bp.beat.fraction * (dur - 1)).toInt())
                .coerceIn(startFrame, startFrame + dur - 1)
            if (!usedFrames.add(fi)) return@mapNotNull null
            val map = linkedMapOf<String, BoneTransform>()
            skeleton.bones.forEach { bone ->
                var tr = bone.restTransform
                fun rot(delta: Float) = tr.copy(
                    localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(
                        tr.localRotationDeg + delta * dir,
                        bone.constraint.minRotationDeg,
                        bone.constraint.maxRotationDeg,
                    )
                )
                tr = when (bone.id) {
                    hipsId -> tr.copy(localX = tr.localX + bp.hipDx * dir, localY = tr.localY + bp.hipDy)
                    spineId -> rot(bp.spineDeg)
                    headId -> rot(bp.headDeg)
                    rArmId -> rot(bp.rArmDeg)
                    lArmId -> rot(bp.lArmDeg)
                    rForearmId -> rot(bp.rForearmDeg)
                    lForearmId -> rot(bp.lForearmDeg)
                    rThighId -> rot(bp.rThighDeg)
                    lThighId -> rot(bp.lThighDeg)
                    rShinId -> rot(bp.rShinDeg)
                    lShinId -> rot(bp.lShinDeg)
                    else -> tr
                }
                map[bone.id] = tr
            }
            BonePoseKeyframe(frameIndex = fi, boneTransforms = map, easing = KeyframeEasing.SMOOTH)
        }.sortedBy { it.frameIndex }
    }

    /**
     * Generates a procedural [AnimationClip] with appropriate beat markers & foot contacts
     * for any supported [ClipActionType].
     */
    fun createActionClip(
        actionType: ClipActionType,
        name: String = "",
        startFrame: Int = 0,
        frameCount: Int = 12,
        fps: Int = 12,
        skeletonId: String? = null,
        characterId: String? = null,
    ): AnimationClip = when (actionType) {
        ClipActionType.WALK -> createWalkCycleClip(
            name = name.ifBlank { "Walk Cycle" },
            startFrame = startFrame,
            frameCount = frameCount.coerceAtLeast(8),
            fps = fps,
            skeletonId = skeletonId,
            characterId = characterId,
        )
        ClipActionType.ATTACK -> createFightSequenceClip(
            name = name.ifBlank { "Combat Combo" },
            startFrame = startFrame,
            frameCount = frameCount.coerceAtLeast(7),
            fps = fps,
            skeletonId = skeletonId,
            characterId = characterId,
        )
        else -> {
            val dur = frameCount.coerceAtLeast(4)
            val endFrame = startFrame + dur - 1
            val isLoop = actionType in setOf(ClipActionType.IDLE, ClipActionType.RUN)
            val events = when (actionType) {
                ClipActionType.RUN -> listOf(
                    ClipEventMarker(0, "L Contact", "CONTACT"),
                    ClipEventMarker(dur / 4, "Flight", "BREAKDOWN"),
                    ClipEventMarker(dur / 2, "R Contact", "CONTACT"),
                    ClipEventMarker((dur * 3) / 4, "Flight", "BREAKDOWN"),
                )
                ClipActionType.JUMP -> listOf(
                    ClipEventMarker(0, "Anticipation", "KEY"),
                    ClipEventMarker(dur / 4, "Launch", "KEY"),
                    ClipEventMarker(dur / 2, "Apex", "KEY"),
                    ClipEventMarker((dur * 3) / 4, "Descent", "BREAKDOWN"),
                    ClipEventMarker(dur - 1, "Land", "CONTACT"),
                )
                ClipActionType.LAND -> listOf(
                    ClipEventMarker(0, "Touchdown", "CONTACT"),
                    ClipEventMarker(dur / 3, "Compression", "KEY"),
                    ClipEventMarker(dur - 1, "Recover", "KEY"),
                )
                ClipActionType.BLOCK -> listOf(
                    ClipEventMarker(0, "Guard Up", "KEY"),
                    ClipEventMarker(dur / 3, "Impact Brace", "IMPACT"),
                    ClipEventMarker(dur - 1, "Reset", "KEY"),
                )
                ClipActionType.HIT, ClipActionType.RECOVER -> listOf(
                    ClipEventMarker(0, "Recoil", "IMPACT"),
                    ClipEventMarker(dur / 2, "Stagger", "KEY"),
                    ClipEventMarker(dur - 1, "Recover", "KEY"),
                )
                ClipActionType.TURN -> listOf(
                    ClipEventMarker(0, "Prep", "KEY"),
                    ClipEventMarker(dur / 3, "Pivot", "BREAKDOWN"),
                    ClipEventMarker((dur * 2) / 3, "Follow-through", "KEY"),
                    ClipEventMarker(dur - 1, "Settle", "CONTACT"),
                )
                ClipActionType.FALL -> listOf(
                    ClipEventMarker(0, "Loss of Balance", "KEY"),
                    ClipEventMarker(dur / 3, "Descent", "BREAKDOWN"),
                    ClipEventMarker((dur * 2) / 3, "Ground Impact", "IMPACT"),
                    ClipEventMarker(dur - 1, "Settle", "CONTACT"),
                )
                else -> listOf(
                    ClipEventMarker(0, "Pose A", "KEY"),
                    ClipEventMarker(dur / 2, "Breakdown", "BREAKDOWN"),
                    ClipEventMarker(dur - 1, "Pose B", "KEY"),
                )
            }
            val footContacts = if (actionType == ClipActionType.RUN) {
                listOf(
                    FootContactInterval("l_foot", startFrame, (startFrame + dur / 6).coerceAtMost(endFrame), 0.03f),
                    FootContactInterval("r_foot", (startFrame + dur / 2).coerceAtMost(endFrame), (startFrame + (dur * 2) / 3).coerceAtMost(endFrame), 0.03f),
                )
            } else emptyList()
            AnimationClip(
                name = name.trim().ifBlank { actionType.label },
                actionType = actionType,
                startFrame = startFrame.coerceAtLeast(0),
                endFrame = endFrame,
                fps = fps.coerceIn(1, 60),
                loop = isLoop,
                keyFrameOffsets = events.filter { it.kind == "KEY" || it.kind == "CONTACT" || it.kind == "IMPACT" }.map { it.frameOffset }.distinct(),
                breakdownOffsets = events.filter { it.kind == "BREAKDOWN" }.map { it.frameOffset }.distinct(),
                easing = KeyframeEasing.SMOOTH,
                skeletonId = skeletonId,
                characterId = characterId,
                events = events,
                footContacts = footContacts,
            )
        }
    }

    /**
     * Generates procedural [BonePoseKeyframe]s for any supported [ClipActionType] so
     * clips like `RUN`, `JUMP`, `LAND`, `BLOCK`, `IDLE`, `HIT`, `RECOVER`, `ATTACK`, and `WALK`
     * all drive real skeletal animation.
     */
    fun generateActionPoseKeyframes(
        actionType: ClipActionType,
        skeleton: SkeletonData,
        startFrame: Int = 0,
        frameCount: Int = 12,
        facingDir: Float = 1f,
        choreography: String = "",
    ): List<BonePoseKeyframe> = when (actionType) {
        ClipActionType.WALK -> generateWalkCyclePoseKeyframes(skeleton, startFrame, frameCount.coerceAtLeast(8))
        ClipActionType.ATTACK -> generateFightSequencePoseKeyframes(skeleton, startFrame, frameCount.coerceAtLeast(7), isAttacker = true, facingDir = facingDir)
        ClipActionType.RUN -> buildPoseKeyframesFromArc(
            skeleton = skeleton,
            startFrame = startFrame,
            dur = frameCount.coerceAtLeast(6),
            facingDir = facingDir,
            arc = listOf(
                SimplePose(0.00f, 0.00f,  0.012f,  16f, -10f,  42f, -48f, -54f, -66f,  36f, -32f,  14f,  52f),
                SimplePose(0.18f, 0.00f, -0.024f,  18f, -12f,  60f, -58f, -68f, -72f,  48f, -44f,  48f,  62f),
                SimplePose(0.36f, 0.00f, -0.016f,  15f, -10f,   8f,  -8f, -50f, -50f,  -4f,   8f,  34f,  42f),
                SimplePose(0.50f, 0.00f,  0.012f,  16f, -10f, -48f,  42f, -66f, -54f, -32f,  36f,  52f,  14f),
                SimplePose(0.68f, 0.00f, -0.024f,  18f, -12f, -58f,  60f, -72f, -68f, -44f,  48f,  62f,  48f),
                SimplePose(0.86f, 0.00f, -0.016f,  15f, -10f,  -8f,   8f, -50f, -50f,   8f,  -4f,  42f,  34f),
                SimplePose(1.00f, 0.00f,  0.012f,  16f, -10f,  42f, -48f, -54f, -66f,  36f, -32f,  14f,  52f),
            ),
        )
        ClipActionType.JUMP -> buildPoseKeyframesFromArc(
            skeleton = skeleton,
            startFrame = startFrame,
            dur = frameCount.coerceAtLeast(5),
            facingDir = facingDir,
            arc = listOf(
                SimplePose(0.00f, 0.00f,  0.042f,  20f, -12f, -52f, -48f, -46f, -42f, -46f, -42f,  68f,  64f),
                SimplePose(0.24f, 0.01f, -0.055f,  -8f,   6f, -118f, -110f, -16f, -18f,  14f,  18f,   8f,  10f),
                SimplePose(0.50f, 0.02f, -0.105f,   8f,  -6f, -84f, -76f, -36f, -38f, -48f, -24f,  72f,  44f),
                SimplePose(0.76f, 0.02f, -0.045f,   4f,   4f, -68f, -62f, -28f, -30f, -22f,  12f,  24f,  18f),
                SimplePose(1.00f, 0.02f,  0.036f,  18f,  -8f,  34f,  28f, -48f, -44f, -38f, -32f,  58f,  52f),
            ),
        )
        ClipActionType.LAND -> buildPoseKeyframesFromArc(
            skeleton = skeleton,
            startFrame = startFrame,
            dur = frameCount.coerceAtLeast(4),
            facingDir = facingDir,
            arc = listOf(
                SimplePose(0.00f, 0.00f,  0.005f,   6f,  -2f, -36f, -32f, -30f, -28f, -18f, -14f,  22f,  18f),
                SimplePose(0.35f, 0.00f,  0.044f,  22f, -12f,  42f,  36f, -52f, -48f, -46f, -42f,  66f,  60f),
                SimplePose(0.72f, 0.00f,  0.012f,   8f,  -4f,  12f,  10f, -24f, -22f, -12f, -10f,  18f,  16f),
                SimplePose(1.00f, 0.00f,  0.000f,   0f,   0f,   0f,   0f,  -8f,  -8f,   0f,   0f,   4f,   4f),
            ),
        )
        ClipActionType.BLOCK -> buildPoseKeyframesFromArc(
            skeleton = skeleton,
            startFrame = startFrame,
            dur = frameCount.coerceAtLeast(4),
            facingDir = facingDir,
            arc = listOf(
                SimplePose(0.00f, 0.00f, 0.008f,   8f,  -6f, -54f, -62f, -86f, -82f, -18f,  16f,  24f,  18f),
                SimplePose(0.38f, -0.02f, 0.016f, -10f,   6f, -66f, -72f, -92f, -88f, -24f,  22f,  32f,  24f),
                SimplePose(0.74f, -0.01f, 0.010f,   2f,  -2f, -58f, -64f, -88f, -84f, -20f,  18f,  26f,  20f),
                SimplePose(1.00f, 0.00f, 0.008f,   8f,  -6f, -54f, -62f, -86f, -82f, -18f,  16f,  24f,  18f),
            ),
        )
        ClipActionType.HIT, ClipActionType.RECOVER -> buildPoseKeyframesFromArc(
            skeleton = skeleton,
            startFrame = startFrame,
            dur = frameCount.coerceAtLeast(4),
            facingDir = facingDir,
            arc = listOf(
                SimplePose(0.00f, -0.03f, 0.008f, -22f, -18f,  48f,  32f, -22f, -26f,  22f, -18f,  28f,  16f),
                SimplePose(0.36f, -0.05f, 0.022f, -28f, -22f,  64f,  44f, -18f, -22f,  28f, -22f,  36f,  22f),
                SimplePose(0.72f, -0.02f, 0.010f, -10f,  -8f,  24f,  12f, -38f, -36f,   8f,  -8f,  18f,  12f),
                SimplePose(1.00f,  0.00f, 0.000f,   4f,  -2f, -16f,  14f, -44f, -38f,  -8f,   8f,  10f,  10f),
            ),
        )
        ClipActionType.IDLE -> buildPoseKeyframesFromArc(
            skeleton = skeleton,
            startFrame = startFrame,
            dur = frameCount.coerceAtLeast(4),
            facingDir = facingDir,
            arc = listOf(
                SimplePose(0.00f, 0.00f,  0.000f,  2f, -1f, -6f,  6f, -14f, -12f, -4f, 4f, 4f, 4f),
                SimplePose(0.50f, 0.00f, -0.007f, -3f,  3f, -12f, 11f, -18f, -16f, -4f, 4f, 6f, 6f),
                SimplePose(1.00f, 0.00f,  0.000f,  2f, -1f, -6f,  6f, -14f, -12f, -4f, 4f, 4f, 4f),
            ),
        )
        ClipActionType.TURN -> buildPoseKeyframesFromArc(
            skeleton = skeleton,
            startFrame = startFrame,
            dur = frameCount.coerceAtLeast(5),
            facingDir = facingDir,
            arc = listOf(
                // Clear starting facing pose -> anticipation dip -> tight profile pivot -> opposite facing settle
                SimplePose(0.00f,  0.00f,  0.000f,   8f, -10f, -24f,  18f, -22f, -14f, -10f,  10f,  10f,  10f, facingScaleX = 1.00f),
                SimplePose(0.24f, -0.01f,  0.018f,  16f, -22f,  34f, -38f, -38f, -46f, -26f,  22f,  32f,  28f, facingScaleX = 0.72f),
                SimplePose(0.50f,  0.00f, -0.014f,   0f,  28f,   6f,  -6f, -48f, -48f,   8f,  -8f,  20f,  20f, facingScaleX = 0.42f),
                SimplePose(0.76f,  0.01f,  0.012f, -14f,  22f, -36f,  34f, -32f, -26f,  22f, -22f,  22f,  18f, facingScaleX = 0.78f),
                SimplePose(1.00f,  0.02f,  0.000f,  -8f,  14f,  22f, -24f, -18f, -22f,  10f, -10f,  10f,  10f, facingScaleX = 1.00f),
            ),
        )
        ClipActionType.FALL -> buildPoseKeyframesFromArc(
            skeleton = skeleton,
            startFrame = startFrame,
            dur = frameCount.coerceAtLeast(5),
            facingDir = facingDir,
            arc = listOf(
                // Loss of balance -> accelerated drop -> ground impact -> slight recoil bounce -> rest on ground
                SimplePose(0.00f,  0.00f,  0.000f, -10f,  -8f, -92f, -66f, -18f, -26f,  26f,  -8f,  18f,  18f, hipRotDeg = -10f),
                SimplePose(0.28f, -0.02f,  0.036f, -18f, -18f, -122f, -94f, -12f, -18f,  40f,  16f,  26f,  38f, hipRotDeg = -36f),
                SimplePose(0.56f, -0.04f,  0.098f, -22f, -14f,  44f,  26f, -40f, -50f, -28f, -18f,  52f,  44f, hipRotDeg = -64f),
                SimplePose(0.78f, -0.06f,  0.128f, -18f,  10f,  64f,  42f, -22f, -32f, -14f,  -6f,  30f,  24f, hipRotDeg = -84f),
                SimplePose(0.90f, -0.06f,  0.114f, -14f,   8f,  52f,  32f, -20f, -26f, -10f,  -4f,  20f,  18f, hipRotDeg = -74f),
                SimplePose(1.00f, -0.06f,  0.124f, -16f,   6f,  48f,  28f, -18f, -24f,  -8f,  -2f,  16f,  14f, hipRotDeg = -80f),
            ),
        )
        ClipActionType.CUSTOM -> buildPoseKeyframesFromArc(
            skeleton = skeleton,
            startFrame = startFrame,
            dur = frameCount.coerceAtLeast(4),
            facingDir = facingDir,
            arc = resolveCustomChoreographyArc(choreography),
        )
    }

    /**
     * Resolves requested free-text choreography for [ClipActionType.CUSTOM] into distinct,
     * expressive pose arcs instead of always returning a single generic animation.
     */
    internal fun resolveCustomChoreographyArc(choreography: String): List<SimplePose> {
        val key = choreography.lowercase(java.util.Locale.ROOT)
        return when {
            key.contains("dodge") || key.contains("evade") || key.contains("sidestep") -> listOf(
                SimplePose(0.00f,  0.00f,  0.008f,   8f,  -6f, -28f,  24f, -36f, -28f, -14f,  12f,  18f,  16f),
                SimplePose(0.32f, -0.06f,  0.046f, -34f,  18f, -58f,  62f, -44f, -52f, -48f,  34f,  62f,  38f, facingScaleX = 0.80f),
                SimplePose(0.68f, -0.05f,  0.032f, -20f,  12f, -42f,  48f, -38f, -42f, -32f,  22f,  44f,  26f),
                SimplePose(1.00f,  0.00f,  0.004f,   6f,  -4f, -22f,  18f, -32f, -26f, -10f,  10f,  14f,  14f),
            )
            key.contains("wave") || key.contains("greet") || key.contains("hello") -> listOf(
                SimplePose(0.00f,  0.00f,  0.000f,   2f,  -4f, -10f, -96f, -14f, -24f,  -2f,   2f,   4f,   4f),
                SimplePose(0.30f,  0.00f, -0.005f,  -4f,   6f,  -8f, -128f, -12f, -42f,  -2f,   2f,   4f,   4f),
                SimplePose(0.60f,  0.00f, -0.005f,  -4f,  -6f,  -8f, -110f, -12f,  12f,  -2f,   2f,   4f,   4f),
                SimplePose(1.00f,  0.00f,  0.000f,   2f,   0f, -10f, -92f, -14f, -18f,  -2f,   2f,   4f,   4f),
            )
            key.contains("bow") || key.contains("salute") || key.contains("respect") -> listOf(
                SimplePose(0.00f,  0.00f,  0.000f,   0f,   0f,   0f,   0f,  -8f,  -8f,   0f,   0f,   4f,   4f),
                SimplePose(0.42f,  0.02f,  0.020f,  52f,  18f,  16f,  12f, -16f, -14f, -20f, -18f,  16f,  14f),
                SimplePose(0.68f,  0.02f,  0.022f,  54f,  20f,  18f,  12f, -16f, -14f, -22f, -18f,  16f,  14f),
                SimplePose(1.00f,  0.00f,  0.000f,   0f,   0f,   0f,   0f,  -8f,  -8f,   0f,   0f,   4f,   4f),
            )
            key.contains("kick") || key.contains("roundhouse") -> listOf(
                SimplePose(0.00f,  0.00f,  0.006f,   6f,  -6f, -38f,  22f, -64f, -52f, -14f,  16f,  20f,  16f),
                SimplePose(0.32f, -0.02f,  0.012f, -14f,   8f, -52f,  44f, -68f, -48f, -58f,  10f,  72f,  14f),
                SimplePose(0.56f,  0.02f, -0.008f, -26f,  12f,  26f, -48f, -56f, -62f, -86f,  12f,   6f,  10f),
                SimplePose(1.00f,  0.00f,  0.004f,   4f,  -4f, -28f,  18f, -54f, -44f, -12f,  12f,  16f,  14f),
            )
            key.contains("emote") || key.contains("cheer") || key.contains("victory") || key.contains("celebrat") -> listOf(
                SimplePose(0.00f,  0.00f,  0.016f,  10f,  -6f, -32f, -28f, -48f, -44f, -24f, -20f,  34f,  30f),
                SimplePose(0.38f,  0.00f, -0.044f,  -6f,  -8f, -138f, -132f, -14f, -16f,  16f, -18f,  24f,  28f),
                SimplePose(0.72f,  0.00f, -0.020f,  -4f,  -4f, -118f, -112f, -22f, -24f,   8f,  -8f,  12f,  14f),
                SimplePose(1.00f,  0.00f,  0.000f,   2f,   0f, -104f, -98f, -24f, -26f,  -4f,   4f,   8f,   8f),
            )
            key.contains("crouch") || key.contains("duck") || key.contains("sneak") -> listOf(
                SimplePose(0.00f,  0.00f,  0.000f,   4f,  -2f,  -8f,   8f, -16f, -14f,  -4f,   4f,   6f,   6f),
                SimplePose(0.45f,  0.01f,  0.064f,  34f, -22f,  34f,  28f, -58f, -52f, -64f, -58f,  86f,  82f),
                SimplePose(1.00f,  0.01f,  0.060f,  30f, -20f,  28f,  22f, -54f, -48f, -60f, -54f,  82f,  78f),
            )
            key.contains("slash") || key.contains("swing") || key.contains("strike") -> listOf(
                SimplePose(0.00f, -0.02f,  0.012f, -18f,  10f, -124f, -42f, -38f, -48f, -18f,  18f,  26f,  18f),
                SimplePose(0.40f,  0.04f,  0.022f,  28f, -14f,  58f,  34f, -12f, -28f, -42f,  36f,  48f,  22f),
                SimplePose(0.75f,  0.03f,  0.016f,  20f, -10f,  42f,  26f, -22f, -32f, -28f,  24f,  34f,  16f),
                SimplePose(1.00f,  0.00f,  0.004f,   4f,  -2f,  -8f,  12f, -36f, -34f, -10f,  10f,  14f,  12f),
            )
            else -> listOf(
                SimplePose(0.00f, 0.00f,  0.000f,   2f,  -2f,  -8f,   8f, -16f, -14f,  -4f,   4f,   6f,   6f),
                SimplePose(0.50f, 0.01f, -0.012f,  12f,  -8f, -42f,  24f, -48f, -32f, -22f,  18f,  24f,  20f),
                SimplePose(1.00f, 0.00f,  0.000f,   2f,  -2f,  -8f,   8f, -16f, -14f,  -4f,   4f,   6f,   6f),
            )
        }
    }

    internal data class SimplePose(
        val frac: Float,
        val hipDx: Float,
        val hipDy: Float,
        val spineDeg: Float,
        val headDeg: Float,
        val rArmDeg: Float,
        val lArmDeg: Float,
        val rForearmDeg: Float,
        val lForearmDeg: Float,
        val rThighDeg: Float,
        val lThighDeg: Float,
        val rShinDeg: Float,
        val lShinDeg: Float,
        val facingScaleX: Float = 1f,
        val hipRotDeg: Float = 0f,
    )

    private fun buildPoseKeyframesFromArc(
        skeleton: SkeletonData,
        startFrame: Int,
        dur: Int,
        facingDir: Float,
        arc: List<SimplePose>,
    ): List<BonePoseKeyframe> {
        val dir = if (facingDir >= 0f) 1f else -1f
        val hipsId = skeleton.bones.firstOrNull { it.name.contains("hip", true) || it.name.contains("root", true) }?.id
        val spineId = skeleton.bones.firstOrNull { it.name.contains("spine", true) || it.name.contains("torso", true) }?.id
        val headId = skeleton.bones.firstOrNull { it.name.contains("head", true) }?.id
        val rArmId = findSideBoneId(skeleton, isRight = true, "upper_arm", "upper arm", "shoulder", "bicep")
            ?: findSideBoneId(skeleton, isRight = true, "arm")
        val lArmId = findSideBoneId(skeleton, isRight = false, "upper_arm", "upper arm", "shoulder", "bicep")
            ?: findSideBoneId(skeleton, isRight = false, "arm")
        val rForearmId = findSideBoneId(skeleton, isRight = true, "forearm", "lower_arm", "lower arm", "elbow")
        val lForearmId = findSideBoneId(skeleton, isRight = false, "forearm", "lower_arm", "lower arm", "elbow")
        val rThighId = findSideBoneId(skeleton, isRight = true, "thigh", "upper_leg", "upper leg")
        val lThighId = findSideBoneId(skeleton, isRight = false, "thigh", "upper_leg", "upper leg")
        val rShinId = findSideBoneId(skeleton, isRight = true, "shin", "calf", "lower_leg", "lower leg", "knee")
        val lShinId = findSideBoneId(skeleton, isRight = false, "shin", "calf", "lower_leg", "lower leg", "knee")

        val usedFrames = mutableSetOf<Int>()
        return arc.mapNotNull { bp ->
            val fi = (startFrame + kotlin.math.round(bp.frac * (dur - 1)).toInt())
                .coerceIn(startFrame, startFrame + dur - 1)
            if (!usedFrames.add(fi)) return@mapNotNull null
            val map = linkedMapOf<String, BoneTransform>()
            skeleton.bones.forEach { bone ->
                var tr = bone.restTransform
                fun rot(delta: Float) = tr.copy(
                    localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(
                        tr.localRotationDeg + delta * dir,
                        bone.constraint.minRotationDeg,
                        bone.constraint.maxRotationDeg,
                    )
                )
                tr = when (bone.id) {
                    hipsId -> tr.copy(
                        localX = tr.localX + bp.hipDx * dir,
                        localY = tr.localY + bp.hipDy,
                        localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(
                            tr.localRotationDeg + bp.hipRotDeg * dir,
                            bone.constraint.minRotationDeg,
                            bone.constraint.maxRotationDeg,
                        ),
                        scaleX = (tr.scaleX * bp.facingScaleX).coerceIn(0.2f, 2f),
                    )
                    spineId -> rot(bp.spineDeg)
                    headId -> rot(bp.headDeg)
                    rArmId -> rot(bp.rArmDeg)
                    lArmId -> rot(bp.lArmDeg)
                    rForearmId -> rot(bp.rForearmDeg)
                    lForearmId -> rot(bp.lForearmDeg)
                    rThighId -> rot(bp.rThighDeg)
                    lThighId -> rot(bp.lThighDeg)
                    rShinId -> rot(bp.rShinDeg)
                    lShinId -> rot(bp.lShinDeg)
                    else -> tr
                }
                map[bone.id] = tr
            }
            BonePoseKeyframe(frameIndex = fi, boneTransforms = map, easing = KeyframeEasing.SMOOTH)
        }.sortedBy { it.frameIndex }
    }
}
