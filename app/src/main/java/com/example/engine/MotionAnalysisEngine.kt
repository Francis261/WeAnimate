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
}
