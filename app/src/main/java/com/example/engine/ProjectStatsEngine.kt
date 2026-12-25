package com.example.engine

import com.example.data.model.ProjectData
import kotlin.math.abs

data class ProjectStats(
    val frameCount: Int,
    val expandedFrameCount: Int,
    val durationSeconds: Float,
    val fps: Int,
    val visibleLayerCount: Int,
    val totalLayerCount: Int,
    val totalStrokes: Int,
    val totalShapes: Int,
    val totalFills: Int,
    val totalTextElements: Int,
    val cameraKeyframeCount: Int,
    val markerCount: Int,
    val sfxCount: Int,
    val blankFrameIndices: List<Int>,
    val perFrameElementCounts: List<Int>,
    val perFrameMotionDeltas: List<Float>,
)

object ProjectStatsEngine {

    fun computeStats(project: ProjectData): ProjectStats {
        var totalStrokes = 0
        var totalShapes = 0
        var totalFills = 0
        var totalText = 0

        val frameCounts = MutableList(project.frameCount.coerceAtLeast(1)) { 0 }
        val blankFrames = mutableListOf<Int>()

        for (f in 0 until project.frameCount) {
            var frameEls = 0
            for (layer in project.layers) {
                if (!layer.isVisible) continue
                val frame = layer.frames.getOrNull(f) ?: continue
                for (el in frame.elements) {
                    if (el.isEraser) continue
                    frameEls++
                    when {
                        el.fillColorArgb != null || el.fillBitmapPath != null -> totalFills++
                        el.textContent != null -> totalText++
                        el.shapeKind != null -> totalShapes++
                        else -> totalStrokes++
                    }
                }
            }
            if (f < frameCounts.size) frameCounts[f] = frameEls
            if (frameEls == 0) blankFrames.add(f)
        }

        val deltas = List(project.frameCount.coerceAtLeast(1)) { f ->
            if (f == 0) 0f else computeFrameMotionDelta(project, f - 1, f)
        }

        return ProjectStats(
            frameCount = project.frameCount,
            expandedFrameCount = project.totalExpandedFrames,
            durationSeconds = project.durationSeconds,
            fps = project.fps,
            visibleLayerCount = project.layers.count { it.isVisible },
            totalLayerCount = project.layers.size,
            totalStrokes = totalStrokes,
            totalShapes = totalShapes,
            totalFills = totalFills,
            totalTextElements = totalText,
            cameraKeyframeCount = project.cameraKeyframes.size,
            markerCount = project.sceneMarkers.size,
            sfxCount = project.sfxClips.size,
            blankFrameIndices = blankFrames,
            perFrameElementCounts = frameCounts,
            perFrameMotionDeltas = deltas,
        )
    }

    /**
     * Normalized 0..1 visual difference metric between two frames across visible layers.
     */
    fun computeFrameMotionDelta(project: ProjectData, prevIdx: Int, currIdx: Int): Float {
        var prevWeight = 0f
        var currWeight = 0f
        var diffSum = 0f
        for (layer in project.layers) {
            if (!layer.isVisible) continue
            val p = layer.frames.getOrNull(prevIdx)
            val c = layer.frames.getOrNull(currIdx)
            val pEls = p?.elements?.count { !it.isEraser } ?: 0
            val cEls = c?.elements?.count { !it.isEraser } ?: 0
            prevWeight += pEls
            currWeight += cEls
            diffSum += abs(cEls - pEls) * 1.5f
            if (p != null && c != null) {
                val pFirst = p.elements.firstOrNull { !it.isEraser && it.points.isNotEmpty() }?.points?.firstOrNull()
                val cFirst = c.elements.firstOrNull { !it.isEraser && it.points.isNotEmpty() }?.points?.firstOrNull()
                if (pFirst != null && cFirst != null) {
                    diffSum += (abs(cFirst.x - pFirst.x) + abs(cFirst.y - pFirst.y)) * 8f
                }
                diffSum += abs(c.transform.offsetX - p.transform.offsetX) * 6f
                diffSum += abs(c.transform.offsetY - p.transform.offsetY) * 6f
                diffSum += abs(c.transform.rotationDeg - p.transform.rotationDeg) / 25f
            }
        }
        val denom = (prevWeight + currWeight).coerceAtLeast(4f)
        return (diffSum / denom).coerceIn(0f, 1f)
    }
}
