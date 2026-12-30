package com.example.ai.artist.spatial

import com.example.ai.artist.AiArtistSceneBuilder
import com.example.ai.artist.AiArtistSceneModel
import com.example.data.model.ProjectData
import java.util.Locale
import kotlin.math.hypot

/**
 * Spatial snapshot of a single tracked object on a single animation frame.
 * Composes directly with [ArtistSceneModel] deterministic object IDs.
 */
data class SpatialObjectTrackPoint(
    val objectId: String,
    val name: String,
    val layerId: String,
    val frameIndex: Int,
    val bounds: SpatialRect,
    val occupiedCells: List<Int>,
    val drawOrder: Int,
    val present: Boolean = true,
) {
    val centerX: Float get() = bounds.centerX
    val centerY: Float get() = bounds.centerY
    val width: Float get() = bounds.width
    val height: Float get() = bounds.height
}

data class SpatialMotionDelta(
    val objectId: String,
    val name: String,
    val fromFrame: Int,
    val toFrame: Int,
    val dx: Float,
    val dy: Float,
    val distance: Float,
    val scaleRatioX: Float,
    val scaleRatioY: Float,
    val enteredCells: List<Int>,
    val exitedCells: List<Int>,
    val appeared: Boolean,
    val disappeared: Boolean,
    val layerOrderChanged: Boolean,
) {
    val speedPerFrame: Float get() {
        val dt = (toFrame - fromFrame).coerceAtLeast(1)
        return distance / dt.toFloat()
    }
}

data class SpatialObjectTrack(
    val objectId: String,
    val name: String,
    val layerId: String,
    val frames: List<SpatialObjectTrackPoint>,
    val deltas: List<SpatialMotionDelta>,
) {
    fun pointAt(frameIndex: Int): SpatialObjectTrackPoint? =
        frames.firstOrNull { it.frameIndex == frameIndex }
}

/**
 * Tracks object positions, sizes, cell occupancy, appearance/disappearance, movement vectors,
 * and layer consistency across animation frames — extending [ArtistSceneModel] without
 * duplicating identity management.
 */
object SpatialFrameTracker {

    fun buildTracks(
        project: ProjectData,
        resolution: SpatialGridResolution = SpatialGridResolution.MEDIUM,
        sceneModel: AiArtistSceneModel? = null,
        frameRange: IntRange = 0 until project.frameCount.coerceAtLeast(1),
    ): Map<String, SpatialObjectTrack> {
        val spec = SpatialGridEngine.specFor(
            resolution,
            (project.aspectRatio * 1000f).toInt().coerceAtLeast(100),
            1000,
        )
        val effectiveScene = sceneModel ?: AiArtistSceneBuilder.sync(AiArtistSceneModel(), project)
        val layerById = project.layers.associateBy { it.id }
        val layerOrder = project.layers.mapIndexed { idx, l -> l.id to idx }.toMap()

        val result = linkedMapOf<String, SpatialObjectTrack>()
        // 1. Track distinct semantic objects (characterId / groupId / label) inside layers first
        for (layer in project.layers) {
            if (layer.isBackgroundFill || !layer.isVisible) continue
            val order = layerOrder[layer.id] ?: 0
            val semanticGroups = linkedMapOf<String, MutableMap<Int, SpatialRect>>()
            for (fi in frameRange) {
                if (fi < 0 || fi >= project.frameCount.coerceAtLeast(1)) continue
                val frame = layer.frames.getOrNull(fi) ?: continue
                for (el in frame.elements) {
                    if (el.isEraser) continue
                    val key = el.characterId?.takeIf { it.isNotBlank() }
                        ?: el.groupId?.takeIf { it.isNotBlank() }?.removePrefix("grp_")
                        ?: el.label?.takeIf { it.isNotBlank() }
                        ?: continue
                    val b = SpatialGridEngine.computeElementBounds(el) ?: continue
                    val perFrame = semanticGroups.getOrPut(key) { linkedMapOf() }
                    val prev = perFrame[fi]
                    perFrame[fi] = if (prev == null) b else prev.union(b)
                }
            }
            if (semanticGroups.isNotEmpty()) {
                for ((key, frameBounds) in semanticGroups) {
                    val sceneMatch = effectiveScene.objects.firstOrNull {
                        it.layerId == layer.id && it.name.equals(key, ignoreCase = true)
                    }
                    val objId = sceneMatch?.objectId ?: "obj_${layer.id}_${key.lowercase().replace(' ', '_')}"
                    val points = frameBounds.entries.sortedBy { it.key }.map { (fi, b) ->
                        SpatialObjectTrackPoint(
                            objectId = objId,
                            name = key,
                            layerId = layer.id,
                            frameIndex = fi,
                            bounds = b,
                            occupiedCells = SpatialGridEngine.cellsForBounds(spec, b),
                            drawOrder = order,
                            present = true,
                        )
                    }
                    if (points.isNotEmpty()) {
                        result[objId] = SpatialObjectTrack(
                            objectId = objId,
                            name = key,
                            layerId = layer.id,
                            frames = points,
                            deltas = computeDeltas(objId, key, points, frameRange),
                        )
                    }
                }
                continue
            }
        }

        // 2. Fall back to AiArtistSceneModel layer-level identities for untagged layers
        for (obj in effectiveScene.objects) {
            if (result.values.any { it.layerId == obj.layerId }) continue
            val layer = layerById[obj.layerId] ?: continue
            if (layer.isBackgroundFill) continue
            val order = layerOrder[obj.layerId] ?: 0
            val points = mutableListOf<SpatialObjectTrackPoint>()

            for (fi in frameRange) {
                if (fi < 0 || fi >= project.frameCount.coerceAtLeast(1)) continue
                val frame = layer.frames.getOrNull(fi)
                val matching = frame?.elements?.filter { el ->
                    !el.isEraser && matchesObject(obj.name, el.characterId, el.partId, el.groupId, el.label, layer.name)
                }.orEmpty()
                val bounds = matching.mapNotNull { SpatialGridEngine.computeElementBounds(it) }
                    .reduceOrNull { acc, r -> acc.union(r) }
                if (bounds != null) {
                    points.add(
                        SpatialObjectTrackPoint(
                            objectId = obj.objectId,
                            name = obj.name,
                            layerId = obj.layerId,
                            frameIndex = fi,
                            bounds = bounds,
                            occupiedCells = SpatialGridEngine.cellsForBounds(spec, bounds),
                            drawOrder = order,
                            present = true,
                        ),
                    )
                }
            }

            if (points.isEmpty()) continue
            val deltas = computeDeltas(obj.objectId, obj.name, points, frameRange)
            result[obj.objectId] = SpatialObjectTrack(
                objectId = obj.objectId,
                name = obj.name,
                layerId = obj.layerId,
                frames = points,
                deltas = deltas,
            )
        }
        return result
    }

    /**
     * Produces a compact previous-frame delta string suitable for injection into the AI prompt.
     */
    fun summarizeFrameDelta(
        project: ProjectData,
        fromFrame: Int,
        toFrame: Int,
        resolution: SpatialGridResolution = SpatialGridResolution.MEDIUM,
        sceneModel: AiArtistSceneModel? = null,
        maxEntries: Int = 4,
    ): String {
        if (fromFrame < 0 || toFrame < 0 || fromFrame == toFrame) return ""
        val lo = minOf(fromFrame, toFrame)
        val hi = maxOf(fromFrame, toFrame)
        val spec = SpatialGridEngine.specFor(
            resolution,
            (project.aspectRatio * 1000f).toInt().coerceAtLeast(100),
            1000,
        )
        val tracks = buildTracks(project, resolution, sceneModel, lo..hi)
        if (tracks.isEmpty()) return ""

        val entries = tracks.values.mapNotNull { track ->
            val d = track.deltas.firstOrNull { it.fromFrame == fromFrame && it.toFrame == toFrame }
                ?: track.deltas.lastOrNull()
                ?: return@mapNotNull null
            when {
                d.appeared -> "${d.name.take(14)}:appeared"
                d.disappeared -> "${d.name.take(14)}:disappeared"
                else -> {
                    val enterTxt = if (d.enteredCells.isNotEmpty()) "+[${SpatialGridEngine.formatRegionLabel(spec, d.enteredCells, 2)}]" else ""
                    String.format(Locale.US, "%s:d(%.2f,%.2f)%s", d.name.take(14), d.dx, d.dy, enterTxt)
                }
            }
        }.take(maxEntries)

        return if (entries.isEmpty()) "" else "ΔF${fromFrame + 1}->F${toFrame + 1}: ${entries.joinToString(",")}"
    }

    private fun computeDeltas(
        objectId: String,
        name: String,
        points: List<SpatialObjectTrackPoint>,
        frameRange: IntRange,
    ): List<SpatialMotionDelta> {
        val byFrame = points.associateBy { it.frameIndex }
        val deltas = mutableListOf<SpatialMotionDelta>()
        var prevFrameIdx: Int? = null
        for (fi in frameRange) {
            val prevIdx = prevFrameIdx
            if (prevIdx != null) {
                val p = byFrame[prevIdx]
                val c = byFrame[fi]
                if (p != null && c != null) {
                    val dx = c.centerX - p.centerX
                    val dy = c.centerY - p.centerY
                    val pSet = p.occupiedCells.toSet()
                    val cSet = c.occupiedCells.toSet()
                    deltas.add(
                        SpatialMotionDelta(
                            objectId = objectId,
                            name = name,
                            fromFrame = prevIdx,
                            toFrame = fi,
                            dx = dx,
                            dy = dy,
                            distance = hypot(dx, dy),
                            scaleRatioX = if (p.width > 1e-4f) c.width / p.width else 1f,
                            scaleRatioY = if (p.height > 1e-4f) c.height / p.height else 1f,
                            enteredCells = (cSet - pSet).sorted(),
                            exitedCells = (pSet - cSet).sorted(),
                            appeared = false,
                            disappeared = false,
                            layerOrderChanged = c.drawOrder != p.drawOrder,
                        ),
                    )
                } else if (p == null && c != null) {
                    deltas.add(
                        SpatialMotionDelta(
                            objectId = objectId,
                            name = name,
                            fromFrame = prevIdx,
                            toFrame = fi,
                            dx = 0f,
                            dy = 0f,
                            distance = 0f,
                            scaleRatioX = 1f,
                            scaleRatioY = 1f,
                            enteredCells = c.occupiedCells,
                            exitedCells = emptyList(),
                            appeared = true,
                            disappeared = false,
                            layerOrderChanged = false,
                        ),
                    )
                } else if (p != null && c == null) {
                    deltas.add(
                        SpatialMotionDelta(
                            objectId = objectId,
                            name = name,
                            fromFrame = prevIdx,
                            toFrame = fi,
                            dx = 0f,
                            dy = 0f,
                            distance = 0f,
                            scaleRatioX = 1f,
                            scaleRatioY = 1f,
                            enteredCells = emptyList(),
                            exitedCells = p.occupiedCells,
                            appeared = false,
                            disappeared = true,
                            layerOrderChanged = false,
                        ),
                    )
                }
            }
            prevFrameIdx = fi
        }
        return deltas
    }

    private fun matchesObject(
        sceneObjectName: String,
        characterId: String?,
        partId: String?,
        groupId: String?,
        label: String?,
        layerName: String,
    ): Boolean {
        val norm = sceneObjectName.trim().lowercase()
        if (norm.isEmpty()) return false
        val layerMatches = layerName.trim().lowercase() == norm
        val charMatches = !characterId.isNullOrBlank() && characterId.trim().lowercase() == norm
        val partMatches = !partId.isNullOrBlank() && partId.trim().lowercase() == norm
        val groupMatches = !groupId.isNullOrBlank() && groupId.trim().lowercase().removePrefix("grp_") == norm
        val labelMatches = !label.isNullOrBlank() && label.trim().lowercase() == norm
        return layerMatches || charMatches || partMatches || groupMatches || labelMatches
    }
}
