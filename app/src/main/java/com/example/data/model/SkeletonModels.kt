package com.example.data.model

import java.util.UUID

/**
 * Local bone transform in clearly documented parent-relative space:
 * - (localX, localY): offset from parent bone tail (or canvas origin for root bones) in normalized [0..1] units.
 * - localRotationDeg: counter-clockwise rotation in degrees relative to parent world rotation.
 * - length: bone segment length along local +X axis in normalized canvas units.
 */
data class BoneTransform(
    val localX: Float = 0f,
    val localY: Float = 0f,
    val localRotationDeg: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
)

data class JointConstraint(
    val minRotationDeg: Float = -180f,
    val maxRotationDeg: Float = 180f,
    val lockPosition: Boolean = false,
)

data class BoneData(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val parentBoneId: String? = null,
    val childBoneIds: List<String> = emptyList(),
    val restTransform: BoneTransform = BoneTransform(),
    val poseTransform: BoneTransform = BoneTransform(),
    val length: Float = 0.1f,
    val constraint: JointConstraint = JointConstraint(),
    val colorArgb: Long = 0xFF00D4FFL,
    val isVisible: Boolean = true,
    val isLocked: Boolean = false,
    val boundPartIds: List<String> = emptyList(),
)

data class IkTarget(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val endBoneId: String,
    val chainLength: Int = 2,
    val targetX: Float,
    val targetY: Float,
    val poleX: Float = 0.5f,
    val poleY: Float = 0.5f,
    val bendClockwise: Boolean = true,
    val preserveEndRotationDeg: Float? = null,
    val enabled: Boolean = true,
    val planted: Boolean = false,
)

data class BoneInfluence(
    val boneId: String,
    val weight: Float,
)

/**
 * Per-element control-point skinning weights (normalized non-negative finite weights).
 */
data class ElementSkinBinding(
    val elementId: String,
    val pointWeights: List<List<BoneInfluence>> = emptyList(),
    val rigidBoneId: String? = null,
)

/**
 * Rigid prop attachment (e.g. weapon, shield, helmet) that follows a bone transform
 * rigidly without stretching or shearing.
 */
data class RigidAttachment(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val boneId: String,
    val elementId: String? = null,
    val partId: String? = null,
    val localOffsetX: Float = 0f,
    val localOffsetY: Float = 0f,
    val localRotationDeg: Float = 0f,
)

data class BonePoseKeyframe(
    val frameIndex: Int,
    val boneTransforms: Map<String, BoneTransform> = emptyMap(),
    val ikTargets: Map<String, Pair<Float, Float>> = emptyMap(),
    val easing: KeyframeEasing = KeyframeEasing.SMOOTH,
)

data class SkeletonData(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Character Rig",
    val version: Int = 1,
    val characterId: String? = null,
    val bones: List<BoneData> = emptyList(),
    val ikTargets: List<IkTarget> = emptyList(),
    val skinBindings: List<ElementSkinBinding> = emptyList(),
    val rigidAttachments: List<RigidAttachment> = emptyList(),
    val poseKeyframes: List<BonePoseKeyframe> = emptyList(),
    val isVisible: Boolean = true,
    val isLocked: Boolean = false,
)
