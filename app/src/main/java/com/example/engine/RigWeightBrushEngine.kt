package com.example.engine

import com.example.data.model.BoneData
import com.example.data.model.BoneInfluence
import com.example.data.model.BoneTransform
import com.example.data.model.ElementSkinBinding
import com.example.data.model.IkTarget
import com.example.data.model.JointConstraint
import com.example.data.model.SkeletonData
import com.example.data.model.StrokeElement
import kotlin.math.hypot

enum class WeightBrushMode(val label: String) {
    ADD("Add"),
    REMOVE("Remove"),
    SMOOTH("Smooth"),
}

/**
 * Interactive skinning weight brush engine (Klad-style rigging workflow) and canonical
 * rig preset builders for 2-bone limb demos and full humanoid hierarchies.
 */
object RigWeightBrushEngine {

    /**
     * Paints skinning weights on [element] for [targetBoneId] inside a normalized circular brush.
     * Guarantees every affected point retains finite, non-negative weights normalized to sum to 1.0.
     */
    fun applyWeightBrush(
        element: StrokeElement,
        existingBinding: ElementSkinBinding?,
        skeleton: SkeletonData,
        targetBoneId: String,
        centerX: Float,
        centerY: Float,
        radiusNorm: Float = 0.09f,
        strength: Float = 0.45f,
        mode: WeightBrushMode = WeightBrushMode.ADD,
    ): ElementSkinBinding {
        if (element.points.isEmpty() || !centerX.isFinite() || !centerY.isFinite()) {
            return existingBinding ?: ElementSkinBinding(element.id)
        }
        val radius = radiusNorm.coerceIn(0.01f, 0.5f)
        val amt = strength.coerceIn(0.02f, 1f)
        val baseBinding = if (existingBinding != null && existingBinding.pointWeights.size == element.points.size) {
            existingBinding
        } else {
            SkeletonEngine.computeAutoWeights(element, skeleton)
        }
        val validBoneIds = skeleton.bones.map { it.id }.toSet()
        if (targetBoneId !in validBoneIds) return baseBinding

        val updated = baseBinding.pointWeights.mapIndexed { idx, rawList ->
            val pt = element.points[idx]
            val dist = hypot((pt.x - centerX).toDouble(), (pt.y - centerY).toDouble()).toFloat()
            if (dist > radius) {
                SkeletonEngine.normalizeWeights(rawList)
            } else {
                val falloff = (1f - dist / radius).coerceIn(0f, 1f)
                val eff = amt * falloff * falloff
                val weightMap = linkedMapOf<String, Float>()
                SkeletonEngine.normalizeWeights(rawList).forEach { inf ->
                    if (inf.boneId in validBoneIds) weightMap[inf.boneId] = inf.weight
                }

                when (mode) {
                    WeightBrushMode.ADD -> {
                        val current = weightMap[targetBoneId] ?: 0f
                        weightMap[targetBoneId] = (current + eff).coerceIn(0f, 1f)
                    }

                    WeightBrushMode.REMOVE -> {
                        val current = weightMap[targetBoneId] ?: 0f
                        val next = (current - eff).coerceAtLeast(0f)
                        if (next <= 1e-4f) weightMap.remove(targetBoneId) else weightMap[targetBoneId] = next
                    }

                    WeightBrushMode.SMOOTH -> {
                        val neighborWeights = mutableMapOf<String, Float>()
                        var neighborCount = 0
                        for (nIdx in listOf(idx - 1, idx + 1)) {
                            val nList = baseBinding.pointWeights.getOrNull(nIdx) ?: continue
                            neighborCount++
                            SkeletonEngine.normalizeWeights(nList).forEach { inf ->
                                if (inf.boneId in validBoneIds) {
                                    neighborWeights[inf.boneId] = (neighborWeights[inf.boneId] ?: 0f) + inf.weight
                                }
                            }
                        }
                        if (neighborCount > 0) {
                            val allKeys = weightMap.keys + neighborWeights.keys
                            val smoothed = linkedMapOf<String, Float>()
                            for (k in allKeys) {
                                val curW = weightMap[k] ?: 0f
                                val avgW = (neighborWeights[k] ?: 0f) / neighborCount.toFloat()
                                val mixed = curW + (avgW - curW) * eff
                                if (mixed > 1e-4f) smoothed[k] = mixed
                            }
                            weightMap.clear()
                            weightMap.putAll(smoothed)
                        }
                    }
                }

                val normalized = SkeletonEngine.normalizeWeights(
                    weightMap.map { (id, w) -> BoneInfluence(id, w) }
                )
                // If REMOVE emptied the point, fall back to the nearest alternate bone (or original)
                if (normalized.isEmpty()) {
                    val fallback = skeleton.bones.firstOrNull { it.id != targetBoneId }?.id ?: targetBoneId
                    listOf(BoneInfluence(fallback, 1f))
                } else {
                    normalized
                }
            }
        }

        return baseBinding.copy(pointWeights = updated, rigidBoneId = null)
    }

    /**
     * Returns the dominant influence weight (0..1) of [boneId] on each point of [element]
     * for live weight-heatmap rendering.
     */
    fun weightsForBone(
        binding: ElementSkinBinding?,
        boneId: String,
        pointCount: Int,
    ): List<Float> {
        if (binding == null || pointCount <= 0) return List(pointCount.coerceAtLeast(0)) { 0f }
        if (binding.rigidBoneId != null) {
            val v = if (binding.rigidBoneId == boneId) 1f else 0f
            return List(pointCount) { v }
        }
        return List(pointCount) { idx ->
            binding.pointWeights.getOrNull(idx)
                ?.firstOrNull { it.boneId == boneId }
                ?.weight
                ?.coerceIn(0f, 1f)
                ?: 0f
        }
    }

    /**
     * Canonical 2-bone arm rig with elbow constraint and hand IK target.
     */
    fun createArmRig(
        name: String = "Arm Rig",
        shoulderX: Float = 0.42f,
        shoulderY: Float = 0.45f,
    ): SkeletonData {
        val upper = BoneData(
            id = "bone_upper_arm",
            name = "Upper Arm",
            parentBoneId = null,
            childBoneIds = listOf("bone_forearm"),
            restTransform = BoneTransform(localX = shoulderX, localY = shoulderY, localRotationDeg = 18f),
            poseTransform = BoneTransform(localX = shoulderX, localY = shoulderY, localRotationDeg = 18f),
            length = 0.14f,
            constraint = JointConstraint(minRotationDeg = -150f, maxRotationDeg = 150f),
            colorArgb = 0xFF00D4FFL,
        )
        val lower = BoneData(
            id = "bone_forearm",
            name = "Forearm",
            parentBoneId = upper.id,
            childBoneIds = listOf("bone_hand"),
            restTransform = BoneTransform(localX = 0f, localY = 0f, localRotationDeg = -28f),
            poseTransform = BoneTransform(localX = 0f, localY = 0f, localRotationDeg = -28f),
            length = 0.13f,
            constraint = JointConstraint(minRotationDeg = -145f, maxRotationDeg = 5f),
            colorArgb = 0xFF00E5A3L,
        )
        val hand = BoneData(
            id = "bone_hand",
            name = "Hand",
            parentBoneId = lower.id,
            restTransform = BoneTransform(localX = 0f, localY = 0f, localRotationDeg = 10f),
            poseTransform = BoneTransform(localX = 0f, localY = 0f, localRotationDeg = 10f),
            length = 0.055f,
            constraint = JointConstraint(minRotationDeg = -75f, maxRotationDeg = 75f),
            colorArgb = 0xFFFFB800L,
        )
        val ik = IkTarget(
            id = "ik_hand",
            name = "Hand IK",
            endBoneId = lower.id,
            targetX = (shoulderX + 0.22f).coerceIn(0.05f, 0.95f),
            targetY = (shoulderY - 0.02f).coerceIn(0.05f, 0.95f),
            bendClockwise = true,
            enabled = true,
        )
        return SkeletonData(
            name = name,
            bones = listOf(upper, lower, hand),
            ikTargets = listOf(ik),
        )
    }

    /**
     * Full bipedal humanoid hierarchy matching the To-Do.md B1 spec:
     * Root/Hips -> Spine -> Chest -> Neck -> Head, L/R Arms, L/R Legs with Hand & Foot IK targets.
     */
    fun createHumanoidRig(
        name: String = "Humanoid Rig",
        hipX: Float = 0.50f,
        hipY: Float = 0.54f,
    ): SkeletonData {
        fun bone(
            id: String,
            label: String,
            parent: String?,
            children: List<String> = emptyList(),
            lx: Float = 0f,
            ly: Float = 0f,
            rot: Float = 0f,
            len: Float = 0.08f,
            minR: Float = -180f,
            maxR: Float = 180f,
            color: Long = 0xFF00D4FFL,
        ) = BoneData(
            id = id,
            name = label,
            parentBoneId = parent,
            childBoneIds = children,
            restTransform = BoneTransform(localX = lx, localY = ly, localRotationDeg = rot),
            poseTransform = BoneTransform(localX = lx, localY = ly, localRotationDeg = rot),
            length = len,
            constraint = JointConstraint(minRotationDeg = minR, maxRotationDeg = maxR),
            colorArgb = color,
        )

        val bones = listOf(
            bone("root_hips", "Hips", null, listOf("spine", "l_thigh", "r_thigh"), hipX, hipY, -90f, 0.05f, -135f, -45f, 0xFFFF1F71L),
            bone("spine", "Spine", "root_hips", listOf("chest"), rot = 0f, len = 0.08f, minR = -40f, maxR = 40f, color = 0xFFFF66A1L),
            bone("chest", "Chest", "spine", listOf("neck", "l_upper_arm", "r_upper_arm"), rot = 0f, len = 0.08f, minR = -35f, maxR = 35f, color = 0xFF3E95FFL),
            bone("neck", "Neck", "chest", listOf("head"), rot = 0f, len = 0.035f, minR = -45f, maxR = 45f, color = 0xFF7AD7F0L),
            bone("head", "Head", "neck", rot = 0f, len = 0.075f, minR = -55f, maxR = 55f, color = 0xFFFFB800L),

            // Left Arm (screen left)
            bone("l_upper_arm", "L Upper Arm", "chest", listOf("l_forearm"), lx = -0.02f, ly = -0.05f, rot = -135f, len = 0.095f, minR = -170f, maxR = 170f, color = 0xFF00E5A3L),
            bone("l_forearm", "L Forearm", "l_upper_arm", listOf("l_hand"), rot = -18f, len = 0.085f, minR = -145f, maxR = 10f, color = 0xFF00D4FFL),
            bone("l_hand", "L Hand", "l_forearm", rot = 0f, len = 0.035f, minR = -75f, maxR = 75f, color = 0xFFFFB800L),

            // Right Arm (screen right)
            bone("r_upper_arm", "R Upper Arm", "chest", listOf("r_forearm"), lx = -0.02f, ly = 0.05f, rot = 135f, len = 0.095f, minR = -170f, maxR = 170f, color = 0xFF00E5A3L),
            bone("r_forearm", "R Forearm", "r_upper_arm", listOf("r_hand"), rot = 18f, len = 0.085f, minR = -10f, maxR = 145f, color = 0xFF00D4FFL),
            bone("r_hand", "R Hand", "r_forearm", rot = 0f, len = 0.035f, minR = -75f, maxR = 75f, color = 0xFFFFB800L),

            // Left Leg
            bone("l_thigh", "L Thigh", "root_hips", listOf("l_shin"), lx = -0.05f, ly = -0.035f, rot = 172f, len = 0.125f, minR = 80f, maxR = 250f, color = 0xFFB388FFL),
            bone("l_shin", "L Shin", "l_thigh", listOf("l_foot"), rot = 10f, len = 0.12f, minR = -5f, maxR = 140f, color = 0xFF7C4DFFL),
            bone("l_foot", "L Foot", "l_shin", rot = -82f, len = 0.05f, minR = -120f, maxR = 30f, color = 0xFFFFB800L),

            // Right Leg
            bone("r_thigh", "R Thigh", "root_hips", listOf("r_shin"), lx = -0.05f, ly = 0.035f, rot = -172f, len = 0.125f, minR = -250f, maxR = -80f, color = 0xFFB388FFL),
            bone("r_shin", "R Shin", "r_thigh", listOf("r_foot"), rot = -10f, len = 0.12f, minR = -140f, maxR = 5f, color = 0xFF7C4DFFL),
            bone("r_foot", "R Foot", "r_shin", rot = 82f, len = 0.05f, minR = -30f, maxR = 120f, color = 0xFFFFB800L),
        )

        val ikTargets = listOf(
            IkTarget(id = "ik_l_hand", name = "L Hand IK", endBoneId = "l_forearm", targetX = hipX - 0.14f, targetY = hipY - 0.02f, poleX = hipX - 0.24f, poleY = hipY - 0.10f, bendClockwise = false, enabled = false),
            IkTarget(id = "ik_r_hand", name = "R Hand IK", endBoneId = "r_forearm", targetX = hipX + 0.14f, targetY = hipY - 0.02f, poleX = hipX + 0.24f, poleY = hipY - 0.10f, bendClockwise = true, enabled = false),
            IkTarget(id = "ik_l_foot", name = "L Foot IK", endBoneId = "l_shin", targetX = hipX - 0.05f, targetY = (hipY + 0.24f).coerceAtMost(0.95f), poleX = hipX + 0.14f, poleY = hipY + 0.12f, bendClockwise = true, enabled = false, planted = true),
            IkTarget(id = "ik_r_foot", name = "R Foot IK", endBoneId = "r_shin", targetX = hipX + 0.05f, targetY = (hipY + 0.24f).coerceAtMost(0.95f), poleX = hipX - 0.14f, poleY = hipY + 0.12f, bendClockwise = false, enabled = false, planted = true),
        )

        return SkeletonData(
            name = name,
            bones = bones,
            ikTargets = ikTargets,
        )
    }
}
