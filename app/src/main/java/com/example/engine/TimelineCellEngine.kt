package com.example.engine

import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import java.util.UUID

data class TimelineCellRef(
    val layerIndex: Int,
    val frameIndex: Int,
)

/**
 * Pure per-layer and cross-layer timeline cell operations so editing, adding,
 * duplicating, deleting, or dragging frames on one layer NEVER unintentionally
 * shifts or mutates frames on other layers.
 */
object TimelineCellEngine {

    private fun padFrames(layer: LayerData, size: Int): MutableList<FrameData> {
        val list = layer.frames.toMutableList()
        while (list.size < size) list.add(FrameData())
        return list
    }

    private fun isFrameEmpty(frame: FrameData): Boolean {
        return frame.elements.isEmpty() &&
            frame.tag == com.example.data.model.FrameTag.NONE &&
            frame.label.isBlank() &&
            frame.holdCount <= 1
    }

    private fun normalizeProjectFrameCount(layers: List<LayerData>, minCount: Int = 1): Pair<Int, List<LayerData>> {
        val maxLen = layers.maxOfOrNull { it.frames.size } ?: minCount
        var finalLen = maxLen.coerceAtLeast(minCount)
        while (finalLen > minCount) {
            val allTailEmpty = layers.all { layer ->
                val f = layer.frames.getOrNull(finalLen - 1)
                f == null || isFrameEmpty(f)
            }
            if (allTailEmpty) finalLen-- else break
        }
        val normalized = layers.map { layer ->
            val padded = padFrames(layer, finalLen)
            layer.copy(frames = padded.take(finalLen))
        }
        return finalLen to normalized
    }

    /**
     * Inserts a blank frame ONLY on [layerIndex] right after [afterFrameIndex].
     * Other layers keep all their existing frame timings completely untouched.
     */
    fun addBlankFrameOnLayer(
        project: ProjectData,
        layerIndex: Int,
        afterFrameIndex: Int,
    ): Pair<ProjectData, Int> {
        if (layerIndex !in project.layers.indices) return project to afterFrameIndex
        val insertPos = (afterFrameIndex + 1).coerceIn(0, project.frameCount)
        val updatedLayers = project.layers.mapIndexed { idx, layer ->
            val frames = padFrames(layer, project.frameCount)
            if (idx == layerIndex) {
                frames.add(insertPos, FrameData())
                layer.copy(frames = frames)
            } else {
                layer.copy(frames = frames)
            }
        }
        val (newCount, normLayers) = normalizeProjectFrameCount(updatedLayers, minCount = (insertPos + 1).coerceAtLeast(project.frameCount))
        val targetFrame = insertPos.coerceIn(0, (newCount - 1).coerceAtLeast(0))
        return project.copy(frameCount = newCount, layers = normLayers) to targetFrame
    }

    /**
     * Duplicates a single frame ONLY on [layerIndex] right after [frameIndex].
     * Other layers keep their exact existing frames untouched.
     */
    fun duplicateFrameOnLayer(
        project: ProjectData,
        layerIndex: Int,
        frameIndex: Int,
    ): Pair<ProjectData, Int> {
        if (layerIndex !in project.layers.indices) return project to frameIndex
        val safeSrc = frameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
        val insertPos = (safeSrc + 1).coerceAtMost(project.frameCount)
        val updatedLayers = project.layers.mapIndexed { idx, layer ->
            val frames = padFrames(layer, project.frameCount)
            if (idx == layerIndex) {
                val src = frames[safeSrc]
                val copy = src.copy(
                    id = UUID.randomUUID().toString(),
                    elements = src.elements.map { it.copy(id = UUID.randomUUID().toString()) },
                )
                frames.add(insertPos, copy)
                layer.copy(frames = frames)
            } else {
                layer.copy(frames = frames)
            }
        }
        val (newCount, normLayers) = normalizeProjectFrameCount(updatedLayers, minCount = (insertPos + 1).coerceAtLeast(project.frameCount))
        return project.copy(frameCount = newCount, layers = normLayers) to insertPos.coerceIn(0, (newCount - 1).coerceAtLeast(0))
    }

    /**
     * Removes [frameIndex] ONLY on [layerIndex], shifting later frames on that layer left by 1.
     * Trailing blank columns empty across ALL layers are trimmed automatically.
     */
    fun deleteFrameOnLayer(
        project: ProjectData,
        layerIndex: Int,
        frameIndex: Int,
    ): Pair<ProjectData, Int> {
        if (layerIndex !in project.layers.indices) return project to frameIndex
        val safeDel = frameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
        val updatedLayers = project.layers.mapIndexed { idx, layer ->
            val frames = padFrames(layer, project.frameCount)
            if (idx == layerIndex) {
                if (frames.size <= 1) {
                    frames[0] = FrameData()
                } else {
                    frames.removeAt(safeDel)
                }
            }
            layer.copy(frames = frames)
        }
        val (newCount, normLayers) = normalizeProjectFrameCount(updatedLayers, minCount = 1)
        val nextFrame = safeDel.coerceIn(0, (newCount - 1).coerceAtLeast(0))
        return project.copy(frameCount = newCount, layers = normLayers) to nextFrame
    }

    /**
     * Moves a single frame cell from ([fromLayer], [fromFrame]) to ([toLayer], [toFrame]).
     * - Same layer: reorders that frame within that layer only (other layers untouched).
     * - Different layer: transfers the frame into the target cell (swapping if target is non-empty,
     *   or leaving a blank slot behind if target is empty).
     */
    fun moveSingleCell(
        project: ProjectData,
        fromLayer: Int,
        fromFrame: Int,
        toLayer: Int,
        toFrame: Int,
    ): ProjectData {
        if (fromLayer !in project.layers.indices || toLayer !in project.layers.indices) return project
        if (fromFrame !in 0 until project.frameCount || toFrame < 0) return project
        if (fromLayer == toLayer && fromFrame == toFrame) return project

        val neededCount = maxOf(project.frameCount, toFrame + 1)
        val mutableLayers = project.layers.map { layer ->
            layer.copy(frames = padFrames(layer, neededCount))
        }.toMutableList()

        if (fromLayer == toLayer) {
            val layer = mutableLayers[fromLayer]
            val frames = layer.frames.toMutableList()
            val moved = frames.removeAt(fromFrame)
            frames.add(toFrame.coerceIn(0, frames.size), moved)
            mutableLayers[fromLayer] = layer.copy(frames = frames)
        } else {
            val srcLayer = mutableLayers[fromLayer]
            val dstLayer = mutableLayers[toLayer]
            val srcFrames = srcLayer.frames.toMutableList()
            val dstFrames = dstLayer.frames.toMutableList()
            val srcCell = srcFrames[fromFrame]
            val dstCell = dstFrames[toFrame]
            dstFrames[toFrame] = srcCell
            srcFrames[fromFrame] = if (isFrameEmpty(dstCell)) FrameData() else dstCell
            mutableLayers[fromLayer] = srcLayer.copy(frames = srcFrames)
            mutableLayers[toLayer] = dstLayer.copy(frames = dstFrames)
        }

        val (newCount, normLayers) = normalizeProjectFrameCount(mutableLayers, minCount = 1)
        return project.copy(frameCount = newCount, layers = normLayers)
    }

    /**
     * Moves or copies multiple selected cells (from any combination of layer rows) into
     * [targetLayer].
     * - When [packContiguously] is true, cells are placed consecutively starting at [startFrame].
     * - When [packContiguously] is false, each cell keeps its original frameIndex column.
     * - When [copyMode] is false, source cells are cleared unless overwritten by a destination cell.
     */
    fun moveOrCopySelectedCells(
        project: ProjectData,
        cells: Set<TimelineCellRef>,
        targetLayer: Int,
        startFrame: Int = 0,
        packContiguously: Boolean = true,
        copyMode: Boolean = false,
    ): ProjectData {
        if (cells.isEmpty() || targetLayer !in project.layers.indices) return project

        val validCells = cells
            .filter { it.layerIndex in project.layers.indices && it.frameIndex in 0 until project.frameCount }
            .sortedWith(compareBy({ it.frameIndex }, { it.layerIndex }))
        if (validCells.isEmpty()) return project

        val maxDestFrame = if (packContiguously) {
            (startFrame.coerceAtLeast(0) + validCells.size - 1)
        } else {
            validCells.maxOf { it.frameIndex }
        }
        val neededCount = maxOf(project.frameCount, maxDestFrame + 1)

        val workLayers = project.layers.map { layer ->
            padFrames(layer, neededCount)
        }.toMutableList()

        // Snapshot source frames BEFORE clearing so overlapping moves stay lossless
        val payloads = validCells.map { ref ->
            val original = workLayers[ref.layerIndex][ref.frameIndex]
            val cloned = original.copy(
                id = UUID.randomUUID().toString(),
                elements = original.elements.map { it.copy(id = UUID.randomUUID().toString()) },
            )
            ref to cloned
        }

        // Clear source slots if moving
        if (!copyMode) {
            validCells.forEach { ref ->
                workLayers[ref.layerIndex][ref.frameIndex] = FrameData()
            }
        }

        // Write into destination layer (merge elements if two selected cells share a column in keep-column mode)
        val dstList = workLayers[targetLayer]
        val writtenFrames = mutableSetOf<Int>()
        payloads.forEachIndexed { idx, (srcRef, payload) ->
            val dstFrame = if (packContiguously) {
                (startFrame.coerceAtLeast(0) + idx)
            } else {
                srcRef.frameIndex
            }
            if (dstFrame in dstList.indices) {
                if (!packContiguously && dstFrame in writtenFrames) {
                    val prev = dstList[dstFrame]
                    dstList[dstFrame] = prev.copy(
                        elements = prev.elements + payload.elements,
                    )
                } else {
                    dstList[dstFrame] = payload
                    writtenFrames.add(dstFrame)
                }
            }
        }

        val updatedLayers = project.layers.mapIndexed { idx, layer ->
            layer.copy(frames = workLayers[idx])
        }
        val (newCount, normLayers) = normalizeProjectFrameCount(updatedLayers, minCount = 1)
        return project.copy(frameCount = newCount, layers = normLayers)
    }

    /**
     * Clears the contents of all selected timeline cells across any layers without
     * shifting unrelated frames on other layers.
     */
    fun clearSelectedCells(
        project: ProjectData,
        cells: Set<TimelineCellRef>,
    ): ProjectData {
        if (cells.isEmpty()) return project
        val byLayer = cells.groupBy({ it.layerIndex }, { it.frameIndex })
        val updatedLayers = project.layers.mapIndexed { lIdx, layer ->
            val targets = byLayer[lIdx] ?: return@mapIndexed layer
            val frames = padFrames(layer, project.frameCount)
            targets.forEach { fIdx ->
                if (fIdx in frames.indices) frames[fIdx] = FrameData()
            }
            layer.copy(frames = frames)
        }
        val (newCount, normLayers) = normalizeProjectFrameCount(updatedLayers, minCount = 1)
        return project.copy(frameCount = newCount, layers = normLayers)
    }
}
