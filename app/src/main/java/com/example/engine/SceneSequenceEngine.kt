package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.example.data.model.FrameData
import com.example.data.model.FrameTag
import com.example.data.model.KeyframeEasing
import com.example.data.model.LayerData
import com.example.data.model.LayerTransform
import com.example.data.model.SceneTransition
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure animation sequence engine covering:
 * - Scene-to-scene visual transitions (Crossfade, Dip Black, Wipe, Slide, Flash)
 * - Keyframe easing curves & auto-interpolation between explicit FrameTag.KEY poses
 * - Cycle-safe parent-child puppet layer hierarchy transform composition
 */
object SceneSequenceEngine {

    /**
     * Evaluates an easing curve at normalized [rawT] in `0f..1f`.
     */
    fun evaluateEasing(easing: KeyframeEasing, rawT: Float): Float {
        val t = rawT.coerceIn(0f, 1f)
        return when (easing) {
            KeyframeEasing.LINEAR -> t
            KeyframeEasing.SMOOTH -> t * t * (3f - 2f * t)
            KeyframeEasing.BOUNCE -> {
                val n1 = 7.5625f
                val d1 = 2.75f
                when {
                    t < 1f / d1 -> n1 * t * t
                    t < 2f / d1 -> {
                        val u = t - 1.5f / d1
                        n1 * u * u + 0.75f
                    }
                    t < 2.5f / d1 -> {
                        val u = t - 2.25f / d1
                        n1 * u * u + 0.9375f
                    }
                    else -> {
                        val u = t - 2.625f / d1
                        n1 * u * u + 0.984375f
                    }
                }
            }
            KeyframeEasing.HOLD -> if (t < 1f) 0f else 1f
        }
    }

    /**
     * Interpolates layer transform properties (`offsetX`, `offsetY`, `scale`, `scaleX`, `scaleY`,
     * `rotationDeg`) smoothly across all frames between explicit [FrameTag.KEY] keyframes.
     * Existing key pose frames keep their exact values untouched.
     */
    fun interpolateBetweenKeyframes(
        frames: List<FrameData>,
        fallbackEasing: KeyframeEasing = KeyframeEasing.SMOOTH,
    ): Pair<List<FrameData>, Int> {
        val keyIndices = frames.mapIndexedNotNull { idx, f ->
            if (f.tag == FrameTag.KEY) idx else null
        }
        if (keyIndices.size < 2) return frames to 0

        val result = frames.toMutableList()
        var updatedCount = 0

        for (seg in 0 until keyIndices.size - 1) {
            val startIdx = keyIndices[seg]
            val endIdx = keyIndices[seg + 1]
            val span = endIdx - startIdx
            if (span <= 1) continue

            val startFrame = result[startIdx]
            val endFrame = result[endIdx]
            val t0 = startFrame.transform
            val t1 = endFrame.transform
            val easing = startFrame.keyframeEasing.takeIf { it != KeyframeEasing.SMOOTH } ?: fallbackEasing

            for (i in (startIdx + 1) until endIdx) {
                val rawT = (i - startIdx).toFloat() / span.toFloat()
                val e = evaluateEasing(easing, rawT)
                val interp = LayerTransform(
                    offsetX = t0.offsetX + (t1.offsetX - t0.offsetX) * e,
                    offsetY = t0.offsetY + (t1.offsetY - t0.offsetY) * e,
                    scale = t0.scale + (t1.scale - t0.scale) * e,
                    rotationDeg = t0.rotationDeg + (t1.rotationDeg - t0.rotationDeg) * e,
                    scaleX = t0.scaleX + (t1.scaleX - t0.scaleX) * e,
                    scaleY = t0.scaleY + (t1.scaleY - t0.scaleY) * e,
                )
                result[i] = result[i].copy(transform = interp)
                updatedCount++
            }
        }
        return result to updatedCount
    }

    /**
     * Composes a layer's transform with all ancestor layers via `parentLayerId` (cycle-safe).
     * Enables parent-child puppet rigging (e.g., Body → Arm → Hand).
     */
    fun resolveHierarchyTransform(
        layers: List<LayerData>,
        layerIndex: Int,
        frameIndex: Int,
    ): LayerTransform {
        val target = layers.getOrNull(layerIndex) ?: return LayerTransform()
        val own = target.frames.getOrNull(frameIndex)?.transform ?: LayerTransform()
        if (target.parentLayerId.isNullOrBlank()) return own

        val byId = layers.associateBy { it.id }
        val chain = mutableListOf(own)
        val visited = mutableSetOf(target.id)
        var cursorId = target.parentLayerId
        while (!cursorId.isNullOrBlank() && visited.add(cursorId)) {
            val parent = byId[cursorId] ?: break
            chain.add(parent.frames.getOrNull(frameIndex)?.transform ?: LayerTransform())
            cursorId = parent.parentLayerId
        }
        if (chain.size == 1) return own

        // Compose from root ancestor down to child
        var acc = LayerTransform()
        for (i in chain.lastIndex downTo 0) {
            acc = composeTransforms(acc, chain[i])
        }
        return acc
    }

    private fun composeTransforms(parent: LayerTransform, child: LayerTransform): LayerTransform {
        val rad = Math.toRadians(parent.rotationDeg.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val sx = parent.scale * parent.scaleX
        val sy = parent.scale * parent.scaleY
        val rx = (child.offsetX * sx) * cosR - (child.offsetY * sy) * sinR
        val ry = (child.offsetX * sx) * sinR + (child.offsetY * sy) * cosR
        return LayerTransform(
            offsetX = parent.offsetX + rx,
            offsetY = parent.offsetY + ry,
            scale = parent.scale * child.scale,
            rotationDeg = parent.rotationDeg + child.rotationDeg,
            scaleX = parent.scaleX * child.scaleX,
            scaleY = parent.scaleY * child.scaleY,
        )
    }

    /**
     * Returns true if setting [candidateParentId] on [childLayerId] would create a cycle.
     */
    fun wouldCreateCycle(
        layers: List<LayerData>,
        childLayerId: String,
        candidateParentId: String?,
    ): Boolean {
        if (candidateParentId.isNullOrBlank()) return false
        if (candidateParentId == childLayerId) return true
        val byId = layers.associateBy { it.id }
        val visited = mutableSetOf(childLayerId)
        var cur: String? = candidateParentId
        while (!cur.isNullOrBlank()) {
            if (!visited.add(cur)) return true
            cur = byId[cur]?.parentLayerId
        }
        return false
    }

    /**
     * Renders a blended transition frame between [fromBmp] (end of Scene A) and [toBmp] (start of Scene B).
     */
    fun renderTransitionBitmap(
        fromBmp: Bitmap,
        toBmp: Bitmap,
        transition: SceneTransition,
        rawProgress: Float,
    ): Bitmap {
        val w = fromBmp.width
        val h = fromBmp.height
        val t = rawProgress.coerceIn(0f, 1f)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        when (transition) {
            SceneTransition.CUT -> {
                canvas.drawBitmap(if (t < 0.5f) fromBmp else toBmp, 0f, 0f, paint)
            }
            SceneTransition.CROSSFADE -> {
                canvas.drawBitmap(fromBmp, 0f, 0f, paint)
                paint.alpha = (t * 255f).toInt().coerceIn(0, 255)
                canvas.drawBitmap(toBmp, 0f, 0f, paint)
            }
            SceneTransition.DIP_BLACK -> {
                canvas.drawColor(Color.BLACK)
                if (t < 0.5f) {
                    paint.alpha = ((1f - t * 2f) * 255f).toInt().coerceIn(0, 255)
                    canvas.drawBitmap(fromBmp, 0f, 0f, paint)
                } else {
                    paint.alpha = (((t - 0.5f) * 2f) * 255f).toInt().coerceIn(0, 255)
                    canvas.drawBitmap(toBmp, 0f, 0f, paint)
                }
            }
            SceneTransition.WIPE_LEFT -> {
                canvas.drawBitmap(fromBmp, 0f, 0f, paint)
                val splitX = (w * (1f - t)).toInt().coerceIn(0, w)
                val src = Rect(splitX, 0, w, h)
                val dst = Rect(splitX, 0, w, h)
                canvas.drawBitmap(toBmp, src, dst, paint)
            }
            SceneTransition.SLIDE_LEFT -> {
                val shift = -(w * t)
                canvas.drawBitmap(fromBmp, shift, 0f, paint)
                canvas.drawBitmap(toBmp, shift + w, 0f, paint)
            }
            SceneTransition.FLASH_WHITE -> {
                if (t < 0.5f) {
                    canvas.drawBitmap(fromBmp, 0f, 0f, paint)
                    paint.color = Color.WHITE
                    paint.alpha = ((t * 2f) * 255f).toInt().coerceIn(0, 255)
                    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
                } else {
                    canvas.drawBitmap(toBmp, 0f, 0f, paint)
                    paint.color = Color.WHITE
                    paint.alpha = (((1f - t) * 2f) * 255f).toInt().coerceIn(0, 255)
                    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
                }
            }
        }
        return out
    }
}
