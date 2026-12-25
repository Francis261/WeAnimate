package com.example.engine

import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import com.example.data.model.TweenEasing
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

data class LoopSeamReport(
    val scorePercent: Int,
    val elementCountDelta: Int,
    val centroidShift: Float,
    val isSeamless: Boolean,
    val recommendation: String,
)

object LoopCheckerEngine {

    /**
     * Evaluates how seamlessly the last frame loops back into the first frame.
     */
    fun evaluateLoopSeam(project: ProjectData): LoopSeamReport {
        if (project.frameCount < 2 || project.layers.isEmpty()) {
            return LoopSeamReport(100, 0, 0f, true, "Add more frames to check loop continuity.")
        }
        val firstIdx = project.effectiveLoopStart
        val lastIdx = project.effectiveLoopEnd
        if (firstIdx == lastIdx) {
            return LoopSeamReport(100, 0, 0f, true, "Loop range is a single frame.")
        }

        var firstCount = 0
        var lastCount = 0
        var firstSumX = 0f
        var firstSumY = 0f
        var firstPts = 0
        var lastSumX = 0f
        var lastSumY = 0f
        var lastPts = 0

        for (layer in project.layers) {
            if (!layer.isVisible) continue
            layer.frames.getOrNull(firstIdx)?.elements?.filter { !it.isEraser }?.forEach { el ->
                firstCount++
                el.points.forEach { p -> firstSumX += p.x; firstSumY += p.y; firstPts++ }
            }
            layer.frames.getOrNull(lastIdx)?.elements?.filter { !it.isEraser }?.forEach { el ->
                lastCount++
                el.points.forEach { p -> lastSumX += p.x; lastSumY += p.y; lastPts++ }
            }
        }

        val countDelta = abs(lastCount - firstCount)
        val centroidShift = if (firstPts > 0 && lastPts > 0) {
            hypot((lastSumX / lastPts) - (firstSumX / firstPts), (lastSumY / lastPts) - (firstSumY / firstPts))
        } else 0f

        val countPenalty = (countDelta * 7f).coerceAtMost(45f)
        val shiftPenalty = (centroidShift * 140f).coerceAtMost(55f)
        val score = (100f - countPenalty - shiftPenalty).roundToInt().coerceIn(0, 100)
        val seamless = score >= 82
        val rec = when {
            score >= 88 -> "Silky smooth loop! Ready to export."
            score >= 68 -> "Slight jump on loop seam — 1 bridge frame will smooth it out."
            else -> "Big jump between last and first frame — try bridging 2–3 frames."
        }
        return LoopSeamReport(score, countDelta, centroidShift, seamless, rec)
    }

    /**
     * Appends smooth bridge transition frames connecting the last frame back to the first frame.
     */
    fun bridgeLoop(project: ProjectData, bridgeCount: Int = 2): ProjectData {
        val count = bridgeCount.coerceIn(1, 4)
        if (project.frameCount < 2 || project.layers.isEmpty()) return project

        val newLayers = project.layers.map { layer ->
            val frames = layer.frames.toMutableList()
            while (frames.size < project.frameCount) frames.add(FrameData())
            val lastFrame = frames[project.frameCount - 1]
            val firstFrame = frames[0]
            val bridges = TweenEngine.generateInBetweens(
                startFrame = lastFrame,
                endFrame = firstFrame,
                inBetweenCount = count,
                easing = TweenEasing.EASE_IN_OUT,
            )
            layer.copy(frames = frames + bridges)
        }
        return project.copy(
            layers = newLayers,
            frameCount = project.frameCount + count,
        )
    }
}
