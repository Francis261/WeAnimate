package com.example.engine

import com.example.data.model.SceneMarker
import kotlin.math.roundToInt

object BeatSyncEngine {

    /**
     * Converts BPM and project FPS to frame interval between beats.
     */
    fun bpmToFramesPerBeat(bpm: Int, fps: Int): Float {
        val safeBpm = bpm.coerceIn(40, 240).toFloat()
        val safeFps = fps.coerceIn(1, 60).toFloat()
        return (safeFps * 60f) / safeBpm
    }

    /**
     * Estimates BPM from a list of tap timestamps in milliseconds.
     */
    fun estimateBpmFromTaps(timestampsMs: List<Long>): Int? {
        if (timestampsMs.size < 2) return null
        val sorted = timestampsMs.sorted()
        val diffs = mutableListOf<Long>()
        for (i in 1 until sorted.size) {
            val d = sorted[i] - sorted[i - 1]
            if (d in 200L..2000L) diffs.add(d)
        }
        if (diffs.isEmpty()) return null
        val avgMs = diffs.average()
        return (60000.0 / avgMs).roundToInt().coerceIn(40, 240)
    }

    /**
     * Computes beat frame indices across a project timeline.
     */
    fun computeBeatFrames(frameCount: Int, fps: Int, bpm: Int, offsetFrames: Int = 0): List<Int> {
        val safeCount = frameCount.coerceAtLeast(1)
        val step = bpmToFramesPerBeat(bpm, fps).coerceAtLeast(1f)
        val beats = linkedSetOf<Int>()
        var cursor = offsetFrames.coerceAtLeast(0).toFloat()
        while (cursor.roundToInt() < safeCount) {
            val idx = cursor.roundToInt().coerceIn(0, safeCount - 1)
            beats.add(idx)
            cursor += step
        }
        return beats.toList()
    }

    /**
     * Generates rhythmic beat SceneMarkers labeled B1, B2, B3...
     */
    fun generateBeatMarkers(
        frameCount: Int,
        fps: Int,
        bpm: Int,
        offsetFrames: Int = 0,
        colorArgb: Long = 0xFF00D4FFL,
    ): List<SceneMarker> {
        return computeBeatFrames(frameCount, fps, bpm, offsetFrames).mapIndexed { beatIdx, frameIdx ->
            SceneMarker(
                frameIndex = frameIdx,
                name = "B${beatIdx + 1}",
                colorArgb = colorArgb,
            )
        }
    }
}
