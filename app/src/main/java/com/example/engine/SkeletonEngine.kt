package com.example.engine

import com.example.data.model.BoneData
import com.example.data.model.BoneInfluence
import com.example.data.model.BonePoseKeyframe
import com.example.data.model.BoneTransform
import com.example.data.model.ElementSkinBinding
import com.example.data.model.IkTarget
import com.example.data.model.KeyframeEasing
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
    val usedPoleVector: Boolean = false,
    val wasJointClamped: Boolean = false,
    val chosenBendClockwise: Boolean = true,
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
        poleX: Float? = null,
        poleY: Float? = null,
    ): TwoBoneIkResult {
        val l1 = upperLength.takeIf { it.isFinite() }?.coerceAtLeast(0.001f) ?: 0.001f
        val l2 = lowerLength.takeIf { it.isFinite() }?.coerceAtLeast(0.001f) ?: 0.001f
        val safeRootX = rootX.takeIf { it.isFinite() } ?: 0.5f
        val safeRootY = rootY.takeIf { it.isFinite() } ?: 0.5f
        val safeTargetX = targetX.takeIf { it.isFinite() } ?: (safeRootX + l1)
        val safeTargetY = targetY.takeIf { it.isFinite() } ?: safeRootY
        val dx = safeTargetX - safeRootX
        val dy = safeTargetY - safeRootY
        val rawDist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val maxReach = l1 + l2 - 0.0005f
        val minReach = kotlin.math.abs(l1 - l2) + 0.0005f
        val isReachable = rawDist in minReach..maxReach
        val d = rawDist.coerceIn(minReach, maxReach)

        val dirAngle = if (rawDist > 1e-6f) atan2(dy.toDouble(), dx.toDouble()).toFloat() else 0f
        val cosA = (((l1 * l1) + (d * d) - (l2 * l2)) / (2f * l1 * d)).coerceIn(-1f, 1f)
        val cosB = (((l1 * l1) + (l2 * l2) - (d * d)) / (2f * l1 * l2)).coerceIn(-1f, 1f)
        val angleA = acos(cosA)
        val angleB = acos(cosB)

        // P0.1: Select bend side using pole vector when valid and off-axis; fall back to bendClockwise.
        var usedPole = false
        var chosenCw = bendClockwise
        if (poleX != null && poleY != null && poleX.isFinite() && poleY.isFinite()) {
            val midCwAngle = dirAngle - angleA
            val midCcwAngle = dirAngle + angleA
            val midCwX = safeRootX + cos(midCwAngle) * l1
            val midCwY = safeRootY + sin(midCwAngle) * l1
            val midCcwX = safeRootX + cos(midCcwAngle) * l1
            val midCcwY = safeRootY + sin(midCcwAngle) * l1
            val distCw = hypot((poleX - midCwX).toDouble(), (poleY - midCwY).toDouble())
            val distCcw = hypot((poleX - midCcwX).toDouble(), (poleY - midCcwY).toDouble())
            if (kotlin.math.abs(distCw - distCcw) > 1e-4) {
                chosenCw = distCw < distCcw
                usedPole = true
            }
        }

        val sign = if (chosenCw) 1f else -1f
        val upperWorldRad = dirAngle - sign * angleA
        val lowerRelRad = sign * (PI.toFloat() - angleB)

        val upperLocalRaw = normalizeSignedDeg((upperWorldRad * (180f / PI.toFloat())) - parentWorldRotDeg)
        val lowerLocalRaw = normalizeSignedDeg(lowerRelRad * (180f / PI.toFloat()))

        val upperLocal = wrapIntoConstraintRange(upperLocalRaw, upperMinDeg, upperMaxDeg)
        val lowerLocal = wrapIntoConstraintRange(lowerLocalRaw, lowerMinDeg, lowerMaxDeg)
        val wasJointClamped = kotlin.math.abs(normalizeSignedDeg(upperLocal - upperLocalRaw)) > 0.05f ||
            kotlin.math.abs(normalizeSignedDeg(lowerLocal - lowerLocalRaw)) > 0.05f

        val finalUpperWorld = (parentWorldRotDeg + upperLocal) * (PI.toFloat() / 180f)
        val finalLowerWorld = (parentWorldRotDeg + upperLocal + lowerLocal) * (PI.toFloat() / 180f)
        val endX = safeRootX + cos(finalUpperWorld) * l1 + cos(finalLowerWorld) * l2
        val endY = safeRootY + sin(finalUpperWorld) * l1 + sin(finalLowerWorld) * l2

        return TwoBoneIkResult(
            upperLocalRotationDeg = upperLocal,
            lowerLocalRotationDeg = lowerLocal,
            endX = endX,
            endY = endY,
            isReachable = isReachable,
            clampedDistance = d,
            usedPoleVector = usedPole,
            wasJointClamped = wasJointClamped,
            chosenBendClockwise = chosenCw,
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

            // Detect whether pole vector is meaningfully placed (ignore uninitialized exact center if bend differs)
            val hasExplicitPole = target.poleX.isFinite() && target.poleY.isFinite() &&
                !(target.poleX == 0.5f && target.poleY == 0.5f)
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
                poleX = if (hasExplicitPole) target.poleX else null,
                poleY = if (hasExplicitPole) target.poleY else null,
            )
            reachability[target.id] = solved.isReachable
            bones[upperIdx] = upper.copy(poseTransform = upper.poseTransform.copy(localRotationDeg = solved.upperLocalRotationDeg))
            bones[lowerIdx] = lower.copy(poseTransform = lower.poseTransform.copy(localRotationDeg = solved.lowerLocalRotationDeg))
        }

        return skeleton.copy(bones = bones) to reachability
    }

    /**
     * P0.2: Evaluates a [SkeletonData] at [frameIndex] by interpolating `poseKeyframes`
     * with shortest-angle rotation wrapping, easing (`LINEAR`, `SMOOTH`, `BOUNCE`, `HOLD`),
     * graceful missing-channel fallback, and optional active IK solving.
     */
    fun evaluateSkeletonAtFrame(
        skeleton: SkeletonData,
        frameIndex: Int,
        applyActiveIk: Boolean = true,
    ): SkeletonData {
        if (skeleton.poseKeyframes.isEmpty()) {
            return if (applyActiveIk && skeleton.ikTargets.any { it.enabled }) {
                applyIkTargets(skeleton).first
            } else skeleton
        }
        val sorted = skeleton.poseKeyframes.sortedBy { it.frameIndex }
        val prevKey = sorted.lastOrNull { it.frameIndex <= frameIndex } ?: sorted.first()
        val nextKey = sorted.firstOrNull { it.frameIndex >= frameIndex } ?: sorted.last()

        val t = when {
            prevKey.frameIndex == nextKey.frameIndex -> 0f
            frameIndex <= prevKey.frameIndex -> 0f
            frameIndex >= nextKey.frameIndex -> 1f
            prevKey.easing == KeyframeEasing.HOLD -> 0f
            else -> {
                val raw = ((frameIndex - prevKey.frameIndex).toFloat() /
                    (nextKey.frameIndex - prevKey.frameIndex).toFloat()).coerceIn(0f, 1f)
                when (prevKey.easing) {
                    KeyframeEasing.LINEAR -> raw
                    KeyframeEasing.SMOOTH -> raw * raw * (3f - 2f * raw)
                    KeyframeEasing.BOUNCE -> evaluateBounceEase(raw)
                    KeyframeEasing.HOLD -> 0f
                }
            }
        }

        val updatedBones = skeleton.bones.map { bone ->
            val a = prevKey.boneTransforms[bone.id] ?: bone.poseTransform
            val b = nextKey.boneTransforms[bone.id] ?: a
            val interp = BoneTransform(
                localX = lerp(a.localX, b.localX, t),
                localY = lerp(a.localY, b.localY, t),
                localRotationDeg = wrapIntoConstraintRange(
                    lerpAngleShortestDeg(a.localRotationDeg, b.localRotationDeg, t),
                    bone.constraint.minRotationDeg,
                    bone.constraint.maxRotationDeg,
                ),
                scaleX = lerp(a.scaleX, b.scaleX, t).coerceIn(0.1f, 4f),
                scaleY = lerp(a.scaleY, b.scaleY, t).coerceIn(0.1f, 4f),
            )
            bone.copy(poseTransform = interp)
        }

        val updatedIks = skeleton.ikTargets.map { ik ->
            val a = prevKey.ikTargets[ik.id]
            val b = nextKey.ikTargets[ik.id] ?: a
            if (a != null && b != null) {
                ik.copy(
                    targetX = lerp(a.first, b.first, t).coerceIn(0.01f, 0.99f),
                    targetY = lerp(a.second, b.second, t).coerceIn(0.01f, 0.99f),
                )
            } else ik
        }

        val posed = skeleton.copy(bones = updatedBones, ikTargets = updatedIks)
        return if (applyActiveIk && posed.ikTargets.any { it.enabled }) {
            applyIkTargets(posed).first
        } else posed
    }

    /** Shortest-angle interpolation (e.g. 359° → 1° passes through 0°). */
    fun lerpAngleShortestDeg(startDeg: Float, endDeg: Float, t: Float): Float {
        val delta = normalizeSignedDeg(endDeg - startDeg)
        return startDeg + delta * t
    }

    private fun lerp(a: Float, b: Float, t: Float): Float =
        if (a.isFinite() && b.isFinite()) a + (b - a) * t else a

    private fun evaluateBounceEase(t: Float): Float {
        val n1 = 7.5625f
        val d1 = 2.75f
        var x = t.coerceIn(0f, 1f)
        return when {
            x < 1f / d1 -> n1 * x * x
            x < 2f / d1 -> { x -= 1.5f / d1; n1 * x * x + 0.75f }
            x < 2.5f / d1 -> { x -= 2.25f / d1; n1 * x * x + 0.9375f }
            else -> { x -= 2.625f / d1; n1 * x * x + 0.984375f }
        }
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
            pointId = pt.pointId,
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

    internal fun wrapIntoConstraintRange(deg: Float, minDeg: Float, maxDeg: Float): Float {
        if (!deg.isFinite()) return 0f.coerceIn(minDeg, maxDeg)
        val norm = normalizeSignedDeg(deg)
        val candidates = floatArrayOf(norm, norm + 360f, norm - 360f)
        val inside = candidates.filter { it in minDeg..maxDeg }
        if (inside.isNotEmpty()) {
            return inside.minByOrNull { kotlin.math.abs(it - deg) } ?: inside.first()
        }
        var best = norm.coerceIn(minDeg, maxDeg)
        var bestDist = kotlin.math.abs(norm - best)
        for (c in candidates) {
            val clamped = c.coerceIn(minDeg, maxDeg)
            val dist = kotlin.math.abs(c - clamped)
            if (dist < bestDist) {
                bestDist = dist
                best = clamped
            }
        }
        return best
    }

    internal fun normalizeSignedDeg(deg: Float): Float {
        var d = deg % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return d
    }
}
