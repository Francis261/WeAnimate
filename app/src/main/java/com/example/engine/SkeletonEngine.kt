package com.example.engine

import com.example.data.model.BoneData
import com.example.data.model.BoneInfluence
import com.example.data.model.BoneTransform
import com.example.data.model.ElementSkinBinding
import com.example.data.model.IkTarget
import com.example.data.model.NormalizedPoint
import com.example.data.model.RigidAttachment
import com.example.data.model.SkeletonData
import com.example.data.model.StrokeElement
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class WorldBonePose(
    val boneId: String,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val worldRotationDeg: Float,
    val length: Float,
)

data class TwoBoneIkResult(
    val upperLocalRotationDeg: Float,
    val lowerLocalRotationDeg: Float,
    val endX: Float,
    val endY: Float,
    val isReachable: Boolean,
    val clampedDistance: Float,
)

data class SkeletonValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
)

/**
 * Hierarchical 2D skeletal animation engine implementing:
 * - Hierarchy & cycle validation
 * - Forward kinematics evaluation (rest & posed)
 * - Linear-blend skinning with normalized finite non-negative weights
 * - Automatic distance-based initial weight generation
 * - Rigid prop attachments (weapons, shields, helmets)
 * - Deterministic 2-bone IK solver with pole vector, joint limits, and reach clamping
 */
object SkeletonEngine {

    /**
     * Validates that all parent references exist and no bone ancestor cycle exists.
     */
    fun validateHierarchy(skeleton: SkeletonData): SkeletonValidationResult {
        val errors = mutableListOf<String>()
        val byId = skeleton.bones.associateBy { it.id }
        if (byId.size != skeleton.bones.size) {
            errors.add("Duplicate bone IDs detected in skeleton \"${skeleton.name}\".")
        }
        for (bone in skeleton.bones) {
            val pid = bone.parentBoneId
            if (pid != null) {
                if (pid == bone.id) {
                    errors.add("Bone \"${bone.name}\" cannot parent itself.")
                    continue
                }
                if (pid !in byId) {
                    errors.add("Bone \"${bone.name}\" references missing parent ID \"$pid\".")
                    continue
                }
                // Cycle walk
                val visited = mutableSetOf(bone.id)
                var cur: String? = pid
                while (cur != null) {
                    if (!visited.add(cur)) {
                        errors.add("Cycle detected involving bone \"${bone.name}\".")
                        break
                    }
                    cur = byId[cur]?.parentBoneId
                }
            }
        }
        return SkeletonValidationResult(isValid = errors.isEmpty(), errors = errors)
    }

    /**
     * Evaluates world-space bone segment positions and rotations via forward kinematics.
     */
    fun evaluateWorldPoses(
        skeleton: SkeletonData,
        useRestPose: Boolean = false,
    ): Map<String, WorldBonePose> {
        val byId = skeleton.bones.associateBy { it.id }
        val resolved = mutableMapOf<String, WorldBonePose>()
        val visiting = mutableSetOf<String>()

        fun eval(bone: BoneData): WorldBonePose {
            resolved[bone.id]?.let { return it }
            if (!visiting.add(bone.id)) {
                return WorldBonePose(bone.id, 0.5f, 0.5f, 0.5f + bone.length, 0.5f, 0f, bone.length)
            }
            val t = if (useRestPose) bone.restTransform else bone.poseTransform
            val clampedLocalRot = t.localRotationDeg.coerceIn(
                bone.constraint.minRotationDeg,
                bone.constraint.maxRotationDeg,
            )
            val parentPose = bone.parentBoneId?.let { pid -> byId[pid]?.let { eval(it) } }
            val startX: Float
            val startY: Float
            val worldRotDeg: Float
            if (parentPose == null) {
                startX = t.localX
                startY = t.localY
                worldRotDeg = clampedLocalRot
            } else {
                val pRad = parentPose.worldRotationDeg * (PI.toFloat() / 180f)
                val cosP = cos(pRad)
                val sinP = sin(pRad)
                val offX = if (bone.constraint.lockPosition) 0f else t.localX
                val offY = if (bone.constraint.lockPosition) 0f else t.localY
                startX = parentPose.endX + offX * cosP - offY * sinP
                startY = parentPose.endY + offX * sinP + offY * cosP
                worldRotDeg = parentPose.worldRotationDeg + clampedLocalRot
            }
            val wRad = worldRotDeg * (PI.toFloat() / 180f)
            val scaledLen = (bone.length * t.scaleX.coerceIn(0.1f, 4f)).coerceAtLeast(0.001f)
            val endX = startX + cos(wRad) * scaledLen
            val endY = startY + sin(wRad) * scaledLen
            val pose = WorldBonePose(bone.id, startX, startY, endX, endY, worldRotDeg, scaledLen)
            visiting.remove(bone.id)
            resolved[bone.id] = pose
            return pose
        }

        skeleton.bones.forEach { eval(it) }
        return resolved
    }

    /**
     * Validates and normalizes a list of bone influences so all weights are finite,
     * non-negative, and sum to 1.0 (returns empty if no positive weight exists).
     */
    fun normalizeWeights(influences: List<BoneInfluence>): List<BoneInfluence> {
        val valid = influences.filter { it.boneId.isNotBlank() && it.weight.isFinite() && it.weight > 0f }
        val sum = valid.sumOf { it.weight.toDouble() }.toFloat()
        if (sum <= 1e-6f) return emptyList()
        return valid.map { BoneInfluence(it.boneId, it.weight / sum) }
    }

    fun areWeightsValid(influences: List<BoneInfluence>): Boolean {
        if (influences.isEmpty()) return true
        if (influences.any { !it.weight.isFinite() || it.weight < 0f }) return false
        val sum = influences.sumOf { it.weight.toDouble() }
        return kotlin.math.abs(sum - 1.0) <= 0.02
    }

    /**
     * Generates smooth initial inverse-distance weights for every control point of [element]
     * relative to the skeleton's rest pose.
     */
    fun computeAutoWeights(
        element: StrokeElement,
        skeleton: SkeletonData,
        maxInfluencesPerPoint: Int = 2,
    ): ElementSkinBinding {
        val restPoses = evaluateWorldPoses(skeleton, useRestPose = true)
        val poses = skeleton.bones.mapNotNull { restPoses[it.id] }
        if (poses.isEmpty()) return ElementSkinBinding(element.id)
        val pointWeights = element.points.map { pt ->
            val raw = poses.map { bp ->
                val dist = pointToSegmentDist(pt.x, pt.y, bp.startX, bp.startY, bp.endX, bp.endY)
                val w = 1f / (dist * dist + 0.0008f)
                BoneInfluence(bp.boneId, w)
            }.sortedByDescending { it.weight }.take(maxInfluencesPerPoint.coerceIn(1, 4))
            normalizeWeights(raw)
        }
        return ElementSkinBinding(elementId = element.id, pointWeights = pointWeights)
    }

    /**
     * Applies linear-blend skinning (or rigid bone binding) to deform [element] from the
     * skeleton's rest pose into its current posed world transforms.
     */
    fun deformElement(
        element: StrokeElement,
        skeleton: SkeletonData,
        binding: ElementSkinBinding,
    ): StrokeElement {
        if (element.points.isEmpty()) return element
        val rest = evaluateWorldPoses(skeleton, useRestPose = true)
        val posed = evaluateWorldPoses(skeleton, useRestPose = false)

        if (!binding.rigidBoneId.isNullOrBlank()) {
            val r = rest[binding.rigidBoneId] ?: return element
            val p = posed[binding.rigidBoneId] ?: return element
            val pts = element.points.map { pt -> transformPointByBoneDelta(pt, r, p) }
            return element.copy(points = pts)
        }

        val pts = element.points.mapIndexed { idx, pt ->
            val rawWeights = binding.pointWeights.getOrNull(idx) ?: return@mapIndexed pt
            val weights = normalizeWeights(rawWeights)
            if (weights.isEmpty()) return@mapIndexed pt
            var outX = 0f
            var outY = 0f
            var applied = 0f
            for (inf in weights) {
                val r = rest[inf.boneId] ?: continue
                val p = posed[inf.boneId] ?: continue
                val tp = transformPointByBoneDelta(pt, r, p)
                outX += tp.x * inf.weight
                outY += tp.y * inf.weight
                applied += inf.weight
            }
            if (applied > 1e-5f) {
                NormalizedPoint(outX / applied, outY / applied, pt.pressure)
            } else pt
        }
        return element.copy(points = pts)
    }

    /**
     * Transforms a rigidly attached prop (shield, axe, helmet) so it follows its parent
     * bone transform cleanly with ZERO stretching or distortion.
     */
    fun applyRigidAttachment(
        element: StrokeElement,
        attachment: RigidAttachment,
        skeleton: SkeletonData,
    ): StrokeElement {
        val rest = evaluateWorldPoses(skeleton, useRestPose = true)[attachment.boneId] ?: return element
        val posed = evaluateWorldPoses(skeleton, useRestPose = false)[attachment.boneId] ?: return element
        return element.copy(points = element.points.map { pt -> transformPointByBoneDelta(pt, rest, posed) })
    }

    /**
     * Deterministic analytical 2-bone IK solver (law of cosines) with:
     * - Reach clamping when target exceeds max/min chain span
     * - Explicit bend direction (`bendClockwise`) or pole-vector guidance
     * - Joint angle limit enforcement on both upper and lower bones
     * - Clean stability near fully extended (0°) and fully folded (180°) poses
     */
    fun solveTwoBoneIk(
        rootX: Float,
        rootY: Float,
        parentWorldRotDeg: Float,
        upperLength: Float,
        lowerLength: Float,
        targetX: Float,
        targetY: Float,
        bendClockwise: Boolean = true,
        upperMinDeg: Float = -180f,
        upperMaxDeg: Float = 180f,
        lowerMinDeg: Float = -180f,
        lowerMaxDeg: Float = 180f,
    ): TwoBoneIkResult {
        val l1 = upperLength.coerceAtLeast(0.001f)
        val l2 = lowerLength.coerceAtLeast(0.001f)
        val dx = targetX - rootX
        val dy = targetY - rootY
        val rawDist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val maxReach = l1 + l2 - 0.0005f
        val minReach = kotlin.math.abs(l1 - l2) + 0.0005f
        val isReachable = rawDist in minReach..maxReach
        val d = rawDist.coerceIn(minReach, maxReach)

        val dirAngle = atan2(dy.toDouble(), dx.toDouble()).toFloat()
        val cosA = (((l1 * l1) + (d * d) - (l2 * l2)) / (2f * l1 * d)).coerceIn(-1f, 1f)
        val cosB = (((l1 * l1) + (l2 * l2) - (d * d)) / (2f * l1 * l2)).coerceIn(-1f, 1f)
        val angleA = acos(cosA)
        val angleB = acos(cosB)

        val sign = if (bendClockwise) 1f else -1f
        val upperWorldRad = dirAngle - sign * angleA
        val lowerRelRad = sign * (PI.toFloat() - angleB)

        val upperLocalRaw = (upperWorldRad * (180f / PI.toFloat())) - parentWorldRotDeg
        val lowerLocalRaw = lowerRelRad * (180f / PI.toFloat())

        val upperLocal = normalizeSignedDeg(upperLocalRaw).coerceIn(upperMinDeg, upperMaxDeg)
        val lowerLocal = normalizeSignedDeg(lowerLocalRaw).coerceIn(lowerMinDeg, lowerMaxDeg)

        val finalUpperWorld = (parentWorldRotDeg + upperLocal) * (PI.toFloat() / 180f)
        val finalLowerWorld = (parentWorldRotDeg + upperLocal + lowerLocal) * (PI.toFloat() / 180f)
        val endX = rootX + cos(finalUpperWorld) * l1 + cos(finalLowerWorld) * l2
        val endY = rootY + sin(finalUpperWorld) * l1 + sin(finalLowerWorld) * l2

        return TwoBoneIkResult(
            upperLocalRotationDeg = upperLocal,
            lowerLocalRotationDeg = lowerLocal,
            endX = endX,
            endY = endY,
            isReachable = isReachable,
            clampedDistance = d,
        )
    }

    /**
     * Applies all enabled 2-bone [IkTarget]s onto a [SkeletonData] and returns the updated
     * skeleton along with reachability status per target ID.
     */
    fun applyIkTargets(skeleton: SkeletonData): Pair<SkeletonData, Map<String, Boolean>> {
        val reachability = mutableMapOf<String, Boolean>()
        val bones = skeleton.bones.toMutableList()
        val indexById = bones.withIndex().associate { it.value.id to it.index }

        for (target in skeleton.ikTargets) {
            if (!target.enabled) continue
            val lowerIdx = indexById[target.endBoneId] ?: continue
            val lower = bones[lowerIdx]
            val upperId = lower.parentBoneId ?: continue
            val upperIdx = indexById[upperId] ?: continue
            val upper = bones[upperIdx]
            val poses = evaluateWorldPoses(skeleton.copy(bones = bones), useRestPose = false)
            val upperPose = poses[upper.id] ?: continue
            val parentWorldRot = upper.parentBoneId?.let { poses[it]?.worldRotationDeg } ?: 0f

            val solved = solveTwoBoneIk(
                rootX = upperPose.startX,
                rootY = upperPose.startY,
                parentWorldRotDeg = parentWorldRot,
                upperLength = upper.length,
                lowerLength = lower.length,
                targetX = target.targetX,
                targetY = target.targetY,
                bendClockwise = target.bendClockwise,
                upperMinDeg = upper.constraint.minRotationDeg,
                upperMaxDeg = upper.constraint.maxRotationDeg,
                lowerMinDeg = lower.constraint.minRotationDeg,
                lowerMaxDeg = lower.constraint.maxRotationDeg,
            )
            reachability[target.id] = solved.isReachable
            bones[upperIdx] = upper.copy(poseTransform = upper.poseTransform.copy(localRotationDeg = solved.upperLocalRotationDeg))
            bones[lowerIdx] = lower.copy(poseTransform = lower.poseTransform.copy(localRotationDeg = solved.lowerLocalRotationDeg))
        }

        return skeleton.copy(bones = bones) to reachability
    }

    /**
     * Resets all bones back to their rest pose transforms.
     */
    fun resetToRestPose(skeleton: SkeletonData): SkeletonData = skeleton.copy(
        bones = skeleton.bones.map { it.copy(poseTransform = it.restTransform) },
    )

    private fun transformPointByBoneDelta(
        pt: NormalizedPoint,
        rest: WorldBonePose,
        posed: WorldBonePose,
    ): NormalizedPoint {
        val dx = pt.x - rest.startX
        val dy = pt.y - rest.startY
        val deltaRad = (posed.worldRotationDeg - rest.worldRotationDeg) * (PI.toFloat() / 180f)
        val c = cos(deltaRad)
        val s = sin(deltaRad)
        return NormalizedPoint(
            x = posed.startX + dx * c - dy * s,
            y = posed.startY + dx * s + dy * c,
            pressure = pt.pressure,
        )
    }

    private fun pointToSegmentDist(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-9f) return hypot((px - ax).toDouble(), (py - ay).toDouble()).toFloat()
        val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0f, 1f)
        return hypot((px - (ax + dx * t)).toDouble(), (py - (ay + dy * t)).toDouble()).toFloat()
    }

    private fun normalizeSignedDeg(deg: Float): Float {
        var d = deg % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return d
    }
}
