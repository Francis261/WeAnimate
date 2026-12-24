package com.example.engine

import android.graphics.Bitmap
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData

/**
 * Generates a speedpaint / drawing-process timelapse sequence from a project's strokes.
 * Reveals strokes progressively across frames, followed by a brief playback flourish of
 * the finished animation so exports look crisp and satisfying on social feeds.
 */
object TimelapseEngine {

    private data class RevealStep(
        val frameIndex: Int,
        val visibleElementCounts: Map<Int, Int>,
    )

    private const val MAX_TIMELAPSE_STEPS = 72

    fun totalStepCount(project: ProjectData, startFrame: Int = 0, endFrame: Int = project.frameCount - 1): Int {
        return buildSteps(project, startFrame, endFrame).size.coerceAtLeast(1)
    }

    fun renderStep(
        project: ProjectData,
        stepIndex: Int,
        width: Int,
        height: Int,
        startFrame: Int = 0,
        endFrame: Int = project.frameCount - 1,
    ): Bitmap {
        val steps = buildSteps(project, startFrame, endFrame)
        if (steps.isEmpty()) {
            return CanvasRenderer.renderProjectFrameToBitmap(
                project = project,
                frameIndex = startFrame.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0)),
                width = width,
                height = height,
                includeOnionSkin = false,
                includeGrid = false,
                applyCamera = true,
            )
        }
        val step = steps[stepIndex.coerceIn(0, steps.lastIndex)]
        val partialLayers = project.layers.mapIndexed { layerIdx, layer ->
            val maxEls = step.visibleElementCounts[layerIdx]
            if (maxEls == null) {
                layer
            } else {
                val updatedFrames = layer.frames.mapIndexed { fIdx, f ->
                    if (fIdx == step.frameIndex) {
                        f.copy(elements = f.elements.take(maxEls.coerceIn(0, f.elements.size)))
                    } else {
                        f
                    }
                }
                layer.copy(frames = updatedFrames)
            }
        }
        val partialProject = project.copy(layers = partialLayers)
        return CanvasRenderer.renderProjectFrameToBitmap(
            project = partialProject,
            frameIndex = step.frameIndex,
            width = width,
            height = height,
            includeOnionSkin = false,
            includeGrid = false,
            applyCamera = true,
        )
    }

    private fun buildSteps(project: ProjectData, startFrame: Int, endFrame: Int): List<RevealStep> {
        if (project.frameCount <= 0 || project.layers.isEmpty()) return emptyList()
        val s = startFrame.coerceIn(0, project.frameCount - 1)
        val e = endFrame.coerceIn(s, project.frameCount - 1)

        val rawSteps = mutableListOf<RevealStep>()
        for (fIdx in s..e) {
            val runningCounts = mutableMapOf<Int, Int>()
            // Initialize every layer to 0 elements for clean draw-in
            project.layers.indices.forEach { runningCounts[it] = 0 }

            var frameHadStrokes = false
            project.layers.forEachIndexed { layerIdx: Int, layer: LayerData ->
                val frame: FrameData = layer.frames.getOrNull(fIdx) ?: return@forEachIndexed
                if (frame.elements.isNotEmpty()) frameHadStrokes = true
                for (elCount in 1..frame.elements.size) {
                    runningCounts[layerIdx] = elCount
                    rawSteps.add(RevealStep(fIdx, runningCounts.toMap()))
                }
            }
            if (!frameHadStrokes) {
                rawSteps.add(RevealStep(fIdx, runningCounts.toMap()))
            }
        }

        // Downsample smoothly if project has lots of strokes so export stays snappy
        val sampled = if (rawSteps.size <= MAX_TIMELAPSE_STEPS - (e - s + 1)) {
            rawSteps
        } else {
            val budget = (MAX_TIMELAPSE_STEPS - (e - s + 1)).coerceAtLeast(12)
            List(budget) { i ->
                val idx = ((i.toFloat() / (budget - 1).coerceAtLeast(1)) * (rawSteps.size - 1)).toInt()
                rawSteps[idx.coerceIn(0, rawSteps.lastIndex)]
            }
        }

        // Append one final full-speed pass of completed frames for payoff!
        val finale = (s..e).map { fIdx ->
            val fullCounts = project.layers.indices.associateWith { lIdx ->
                project.layers[lIdx].frames.getOrNull(fIdx)?.elements?.size ?: 0
            }
            RevealStep(fIdx, fullCounts)
        }
        return sampled + finale
    }
}
