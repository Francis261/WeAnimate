package com.example.engine

import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import java.util.UUID

object LayerCleanupEngine {

    /**
     * Merges layer at [layerIndex] down into [layerIndex - 1].
     */
    fun mergeLayerDown(project: ProjectData, layerIndex: Int): ProjectData {
        if (layerIndex <= 0 || layerIndex >= project.layers.size) return project
        val upper = project.layers[layerIndex]
        val lower = project.layers[layerIndex - 1]
        val mergedFrames = List(project.frameCount) { fIdx ->
            val lFrame = lower.frames.getOrNull(fIdx) ?: FrameData()
            val uFrame = upper.frames.getOrNull(fIdx) ?: FrameData()
            lFrame.copy(elements = lFrame.elements + uFrame.elements)
        }
        val nextLayers = project.layers.toMutableList()
        nextLayers[layerIndex - 1] = lower.copy(frames = mergedFrames)
        nextLayers.removeAt(layerIndex)
        return project.copy(layers = nextLayers)
    }

    /**
     * Flattens all currently visible layers into a single layer while preserving hidden layers.
     */
    fun flattenVisibleLayers(project: ProjectData): ProjectData {
        val visible = project.layers.filter { it.isVisible }
        if (visible.size <= 1) return project
        val hidden = project.layers.filterNot { it.isVisible }
        val flattenedFrames = List(project.frameCount) { fIdx ->
            val combined = visible.flatMap { layer ->
                layer.frames.getOrNull(fIdx)?.elements.orEmpty()
            }
            FrameData(elements = combined)
        }
        val merged = LayerData(name = "Merged Layer", frames = flattenedFrames)
        return project.copy(layers = hidden + merged)
    }

    /**
     * Copies the elements from [sourceFrameIndex] across every frame of the given layer.
     * Ideal for static props, backgrounds, or character torsos.
     */
    fun spreadFrameToAll(layer: LayerData, frameCount: Int, sourceFrameIndex: Int): LayerData {
        val src = layer.frames.getOrNull(sourceFrameIndex) ?: return layer
        val copied = List(frameCount.coerceAtLeast(1)) { idx ->
            if (idx == sourceFrameIndex) src
            else src.copy(
                id = UUID.randomUUID().toString(),
                elements = src.elements.map { el -> el.copy(id = UUID.randomUUID().toString()) },
            )
        }
        return layer.copy(frames = copied)
    }

    /**
     * Trims trailing completely empty frames across all visible layers (keeps at least 2 frames).
     */
    fun trimBlankTailFrames(project: ProjectData): Pair<ProjectData, Int> {
        var lastNonEmpty = -1
        for (f in 0 until project.frameCount) {
            val hasInk = project.layers.any { layer ->
                layer.frames.getOrNull(f)?.elements?.any { !it.isEraser } == true
            }
            if (hasInk) lastNonEmpty = f
        }
        val newCount = (lastNonEmpty + 1).coerceAtLeast(2).coerceAtMost(project.frameCount)
        val removed = project.frameCount - newCount
        if (removed <= 0) return project to 0
        val trimmedLayers = project.layers.map { l ->
            l.copy(frames = l.frames.take(newCount))
        }
        return project.copy(
            frameCount = newCount,
            layers = trimmedLayers,
            loopInFrame = project.loopInFrame?.takeIf { it < newCount },
            loopOutFrame = project.loopOutFrame?.takeIf { it < newCount },
        ) to removed
    }
}
