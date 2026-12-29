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

    /**
     * Generates expressive pose keyframes across all 7 combat beats for either the
     * [isAttacker] = true fighter (coil → slash lunge → follow-through → recover) or
     * [isAttacker] = false defender (guard → stagger recoil → brace → reset).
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
        val rArmId = skeleton.bones.firstOrNull { it.name.contains("r", true) && (it.name.contains("upper", true) || it.name.contains("shoulder", true) || it.name.contains("arm", true)) }?.id
        val lArmId = skeleton.bones.firstOrNull { it.name.contains("l", true) && (it.name.contains("upper", true) || it.name.contains("shoulder", true) || it.name.contains("arm", true)) }?.id
        val rThighId = skeleton.bones.firstOrNull { it.name.contains("r", true) && it.name.contains("thigh", true) }?.id
        val lThighId = skeleton.bones.firstOrNull { it.name.contains("l", true) && it.name.contains("thigh", true) }?.id

        data class BeatPose(
            val beat: FightBeat,
            val hipDx: Float,
            val hipDy: Float,
            val spineDeg: Float,
            val headDeg: Float,
            val rArmDeg: Float,
            val lArmDeg: Float,
            val rThighDeg: Float,
            val lThighDeg: Float,
        )

        val arc = if (isAttacker) {
            listOf(
                BeatPose(FightBeat.STANCE_OPEN,   0.00f,  0.000f,   8f,  -4f,  -20f,  25f, -12f,  12f),
                BeatPose(FightBeat.ANTICIPATION, -0.04f,  0.020f, -18f,  10f, -110f,  45f, -22f,  16f),
                BeatPose(FightBeat.ATTACK,        0.09f,  0.012f,  28f, -12f,   65f, -35f,  28f, -26f),
                BeatPose(FightBeat.IMPACT,        0.11f,  0.018f,  34f, -14f,   82f, -45f,  32f, -30f),
                BeatPose(FightBeat.REACTION,      0.07f,  0.010f,  20f,  -8f,   50f, -20f,  18f, -16f),
                BeatPose(FightBeat.RECOVERY,      0.02f,  0.004f,  12f,  -5f,    5f,  10f,  -2f,   6f),
                BeatPose(FightBeat.STANCE_CLOSE,  0.00f,  0.000f,   8f,  -4f,  -20f,  25f, -12f,  12f),
            )
        } else {
            listOf(
                BeatPose(FightBeat.STANCE_OPEN,   0.00f,  0.000f,  -6f,   3f,   18f, -22f,  10f, -10f),
                BeatPose(FightBeat.ANTICIPATION,  0.01f,  0.014f,  -2f,   2f,  -38f, -52f,  14f, -12f),
                BeatPose(FightBeat.ATTACK,        0.02f,  0.020f,   6f,  -4f,  -58f, -65f,  18f, -18f),
                BeatPose(FightBeat.IMPACT,        0.06f,  0.010f,  24f,  22f,   45f,  20f, -20f,  24f),
                BeatPose(FightBeat.REACTION,      0.09f,  0.024f,  32f,  26f,   62f,  36f, -28f,  30f),
                BeatPose(FightBeat.RECOVERY,      0.03f,  0.008f,  10f,   8f,   28f, -10f,  -6f,  12f),
                BeatPose(FightBeat.STANCE_CLOSE,  0.00f,  0.000f,  -6f,   3f,   18f, -22f,  10f, -10f),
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
                when (bone.id) {
                    hipsId -> tr = tr.copy(localX = tr.localX + bp.hipDx * dir, localY = tr.localY + bp.hipDy)
                    spineId -> tr = tr.copy(localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(tr.localRotationDeg + bp.spineDeg * dir, bone.constraint.minRotationDeg, bone.constraint.maxRotationDeg))
                    headId -> tr = tr.copy(localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(tr.localRotationDeg + bp.headDeg * dir, bone.constraint.minRotationDeg, bone.constraint.maxRotationDeg))
                    rArmId -> tr = tr.copy(localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(tr.localRotationDeg + bp.rArmDeg * dir, bone.constraint.minRotationDeg, bone.constraint.maxRotationDeg))
                    lArmId -> tr = tr.copy(localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(tr.localRotationDeg + bp.lArmDeg * dir, bone.constraint.minRotationDeg, bone.constraint.maxRotationDeg))
                    rThighId -> tr = tr.copy(localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(tr.localRotationDeg + bp.rThighDeg * dir, bone.constraint.minRotationDeg, bone.constraint.maxRotationDeg))
                    lThighId -> tr = tr.copy(localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(tr.localRotationDeg + bp.lThighDeg * dir, bone.constraint.minRotationDeg, bone.constraint.maxRotationDeg))
                }
                map[bone.id] = tr
            }
            BonePoseKeyframe(frameIndex = fi, boneTransforms = map, easing = KeyframeEasing.SMOOTH)
        }.sortedBy { it.frameIndex }
    }
}
