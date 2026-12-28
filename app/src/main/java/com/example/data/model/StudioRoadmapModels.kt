package com.example.data.model

import java.util.UUID

/**
 * User-authored pinned note anchored to a canvas position or target layer/element.
 * Surfaced in AI inspection context while unresolved; never rendered as exported artwork.
 */
data class CanvasAnnotation(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val targetLayerId: String? = null,
    val targetElementId: String? = null,
    val frameIndex: Int? = null,
    val isResolved: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
)

enum class ClipActionType(val label: String) {
    IDLE("Idle"),
    WALK("Walk"),
    RUN("Run"),
    JUMP("Jump"),
    LAND("Land"),
    TURN("Turn"),
    ATTACK("Attack"),
    BLOCK("Block"),
    HIT("Hit Reaction"),
    FALL("Fall"),
    RECOVER("Recover"),
    CUSTOM("Custom"),
}

data class ClipEventMarker(
    val frameOffset: Int,
    val label: String,
    val kind: String = "CONTACT", // CONTACT | PASSING | RELEASE | IMPACT | CUSTOM
)

/**
 * Reusable animation clip defining timing, key/breakdown frames, easing, root motion,
 * events, and optional skeleton/character binding.
 */
data class AnimationClip(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val actionType: ClipActionType = ClipActionType.CUSTOM,
    val startFrame: Int = 0,
    val endFrame: Int = 11,
    val fps: Int = 12,
    val loop: Boolean = true,
    val keyFrameOffsets: List<Int> = emptyList(),
    val breakdownOffsets: List<Int> = emptyList(),
    val easing: KeyframeEasing = KeyframeEasing.SMOOTH,
    val rootMotionEnabled: Boolean = false,
    val skeletonId: String? = null,
    val characterId: String? = null,
    val events: List<ClipEventMarker> = emptyList(),
) {
    val durationFrames: Int
        get() = (endFrame - startFrame + 1).coerceAtLeast(1)
}
