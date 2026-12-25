package com.example.engine

import com.example.data.model.FrameData
import com.example.data.model.LayerRigConfig
import com.example.data.model.LayerTransform
import kotlin.math.cos
import kotlin.math.sin

object RigEngine {

    /**
     * Evaluates a smooth pivoted transform rotating around (pivotX, pivotY) so that
     * limbs or props swing naturally from their pinned joint.
     */
    fun computePivotedTransform(
        pivotX: Float,
        pivotY: Float,
        angleDeg: Float,
        scale: Float = 1f,
    ): LayerTransform {
        val rad = Math.toRadians(angleDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        // Keep pivot stationary in canvas space relative to center (0.5, 0.5)
        val dx = pivotX - 0.5f
        val dy = pivotY - 0.5f
        val rotDx = (dx * cosA - dy * sinA) * scale
        val rotDy = (dx * sinA + dy * cosA) * scale
        return LayerTransform(
            offsetX = dx - rotDx,
            offsetY = dy - rotDy,
            scale = scale,
            rotationDeg = angleDeg,
        )
    }

    /**
     * Bakes a smooth pivoted swing animation across startFrame..endFrame directly into
     * each frame's LayerTransform so export, playback, and onion skin work seamlessly.
     */
    fun bakeSwingAnimation(
        frames: MutableList<FrameData>,
        rig: LayerRigConfig,
        startFrame: Int,
        endFrame: Int,
        easeInOut: Boolean = true,
        pingPong: Boolean = false,
    ): MutableList<FrameData> {
        if (frames.isEmpty()) return frames
        val sIdx = startFrame.coerceIn(0, frames.lastIndex)
        val eIdx = endFrame.coerceIn(sIdx, frames.lastIndex)
        val span = (eIdx - sIdx).coerceAtLeast(1)

        for (f in sIdx..eIdx) {
            val rawT = (f - sIdx).toFloat() / span.toFloat()
            val t = if (pingPong) {
                if (rawT <= 0.5f) rawT * 2f else (1f - rawT) * 2f
            } else rawT
            val eased = if (easeInOut) t * t * (3f - 2f * t) else t
            val angle = rig.swingStartDeg + (rig.swingEndDeg - rig.swingStartDeg) * eased
            val existing = frames[f]
            val pivoted = computePivotedTransform(
                pivotX = rig.pivotX,
                pivotY = rig.pivotY,
                angleDeg = angle,
                scale = existing.transform.scale,
            )
            frames[f] = existing.copy(transform = pivoted)
        }
        return frames
    }
}
