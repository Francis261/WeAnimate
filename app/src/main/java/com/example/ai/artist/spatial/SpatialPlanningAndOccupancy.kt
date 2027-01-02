package com.example.ai.artist.spatial

import com.example.ai.artist.AiArtistSceneModel
import com.example.ai.artist.ArtistLayerRole
import com.example.ai.artist.ArtistViewportMode
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import java.util.Locale

enum class SpatialRelationKind {
    ABOVE,
    BELOW,
    INSIDE,
    CONTAINS,
    OVERLAPS,
    BEHIND,
    IN_FRONT_OF,
    LEFT_OF,
    RIGHT_OF,
}

data class SpatialRelationship(
    val kind: SpatialRelationKind,
    val targetObjectId: String,
    val note: String = "",
)

data class SpatialObjectPlan(
    val id: String,
    val name: String,
    val type: String = "OBJECT",
    val regionCells: List<Int> = emptyList(),
    val bounds: SpatialRect,
    val layerName: String = "",
    val drawOrder: Int = 0,
    val depthPlane: String = "MIDGROUND",
    val opacity: Float = 1f,
    val allowOverlap: Boolean = false,
    val relationships: List<SpatialRelationship> = emptyList(),
) {
    val centerX: Float get() = bounds.centerX
    val centerY: Float get() = bounds.centerY
    val width: Float get() = bounds.width
    val height: Float get() = bounds.height
}

data class SpatialPlanConflict(
    val severity: String, // BLOCKER | WARNING
    val objectId: String,
    val otherObjectId: String? = null,
    val kind: String, // OUT_OF_BOUNDS | UNINTENDED_OVERLAP | DEPTH_ORDER | RELATION_MISMATCH | INVALID_CELL
    val message: String,
)

data class SpatialScenePlan(
    val resolution: SpatialGridResolution = SpatialGridResolution.MEDIUM,
    val objects: List<SpatialObjectPlan> = emptyList(),
    val conflicts: List<SpatialPlanConflict> = emptyList(),
) {
    val hasBlockers: Boolean get() = conflicts.any { it.severity == "BLOCKER" }

    fun toCompactPromptSummary(spec: SpatialGridSpec, maxChars: Int = 600): String {
        if (objects.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append("SPATIAL_PLAN(${spec.cols}x${spec.rows}): ")
        objects.sortedBy { it.drawOrder }.forEachIndexed { idx, obj ->
            if (idx > 0) sb.append("; ")
            val cells = if (obj.regionCells.isNotEmpty()) obj.regionCells else SpatialGridEngine.cellsForBounds(spec, obj.bounds)
            val entry = "${obj.name}[${SpatialGridEngine.formatRegionLabel(spec, cells, 4)}]" +
                "@(${fmt(obj.centerX)},${fmt(obj.centerY)}) ${fmt(obj.width)}x${fmt(obj.height)} z=${obj.drawOrder}"
            if (sb.length + entry.length + 12 > maxChars) {
                sb.append("...(+${objects.size - idx} more)")
                return sb.toString()
            }
            sb.append(entry)
        }
        if (conflicts.isNotEmpty() && sb.length + 40 < maxChars) {
            sb.append(" | CONFLICTS=${conflicts.size}")
        }
        return sb.toString()
    }

    private fun fmt(v: Float): String = String.format(Locale.US, "%.2f", v)
}

/**
 * Validates spatial plans before drawing begins so conflicts, clipped objects, and inverted
 * layer orders are caught before strokes are placed on the canvas.
 */
object SpatialPlanner {

    fun buildAndValidatePlan(
        resolution: SpatialGridResolution,
        objects: List<SpatialObjectPlan>,
        canvasWidth: Int = 1000,
        canvasHeight: Int = 1000,
    ): SpatialScenePlan {
        val spec = SpatialGridEngine.specFor(resolution, canvasWidth, canvasHeight)
        val normalized = objects.map { obj ->
            val resolvedCells = if (obj.regionCells.isEmpty()) {
                SpatialGridEngine.cellsForBounds(spec, obj.bounds)
            } else obj.regionCells
            obj.copy(regionCells = resolvedCells)
        }
        val conflicts = detectConflicts(spec, normalized)
        return SpatialScenePlan(resolution = resolution, objects = normalized, conflicts = conflicts)
    }

    fun detectConflicts(spec: SpatialGridSpec, objects: List<SpatialObjectPlan>): List<SpatialPlanConflict> {
        val conflicts = mutableListOf<SpatialPlanConflict>()
        val byId = objects.associateBy { it.id }

        for (obj in objects) {
            if (obj.bounds.isOutOfCanvas()) {
                conflicts.add(
                    SpatialPlanConflict(
                        severity = "WARNING",
                        objectId = obj.id,
                        kind = "OUT_OF_BOUNDS",
                        message = "\"${obj.name}\" extends outside canvas bounds [0..1].",
                    ),
                )
            }
            val cellCheck = SpatialGridEngine.validateCellIds(spec, obj.regionCells)
            if (!cellCheck.isValid) {
                conflicts.add(
                    SpatialPlanConflict(
                        severity = "BLOCKER",
                        objectId = obj.id,
                        kind = "INVALID_CELL",
                        message = "\"${obj.name}\" has invalid cells: ${cellCheck.errors.joinToString("; ")}",
                    ),
                )
            }
            for (rel in obj.relationships) {
                val target = byId[rel.targetObjectId] ?: continue
                if (!satisfiesRelationship(obj, target, rel.kind)) {
                    val isDepth = rel.kind == SpatialRelationKind.BEHIND || rel.kind == SpatialRelationKind.IN_FRONT_OF
                    conflicts.add(
                        SpatialPlanConflict(
                            severity = if (isDepth) "BLOCKER" else "WARNING",
                            objectId = obj.id,
                            otherObjectId = target.id,
                            kind = if (isDepth) "DEPTH_ORDER" else "RELATION_MISMATCH",
                            message = "\"${obj.name}\" violates ${rel.kind.name} \"${target.name}\".",
                        ),
                    )
                }
            }
        }

        // Check unintended substantial overlaps on the same depth plane
        for (i in objects.indices) {
            val a = objects[i]
            for (j in i + 1 until objects.size) {
                val b = objects[j]
                val explicitlyRelated = a.relationships.any { it.targetObjectId == b.id && it.kind in OVERLAP_ALLOWED_RELATIONS } ||
                    b.relationships.any { it.targetObjectId == a.id && it.kind in OVERLAP_ALLOWED_RELATIONS }
                if (a.allowOverlap || b.allowOverlap || explicitlyRelated) continue
                val inter = a.bounds.intersectionArea(b.bounds)
                val minArea = minOf(a.bounds.area, b.bounds.area).coerceAtLeast(1e-6f)
                val overlapRatio = inter / minArea
                if (overlapRatio > 0.35f && a.depthPlane == b.depthPlane && a.layerName == b.layerName) {
                    conflicts.add(
                        SpatialPlanConflict(
                            severity = "WARNING",
                            objectId = a.id,
                            otherObjectId = b.id,
                            kind = "UNINTENDED_OVERLAP",
                            message = "\"${a.name}\" and \"${b.name}\" overlap ${(overlapRatio * 100).toInt()}% on the same layer/plane.",
                        ),
                    )
                }
            }
        }
        return conflicts
    }

    fun satisfiesRelationship(a: SpatialObjectPlan, b: SpatialObjectPlan, kind: SpatialRelationKind): Boolean =
        when (kind) {
            SpatialRelationKind.ABOVE -> a.centerY < b.centerY
            SpatialRelationKind.BELOW -> a.centerY > b.centerY
            SpatialRelationKind.LEFT_OF -> a.centerX < b.centerX
            SpatialRelationKind.RIGHT_OF -> a.centerX > b.centerX
            SpatialRelationKind.BEHIND -> a.drawOrder < b.drawOrder
            SpatialRelationKind.IN_FRONT_OF -> a.drawOrder > b.drawOrder
            SpatialRelationKind.OVERLAPS -> a.bounds.intersects(b.bounds)
            SpatialRelationKind.INSIDE ->
                a.bounds.left >= b.bounds.left - 0.02f &&
                    a.bounds.top >= b.bounds.top - 0.02f &&
                    a.bounds.right <= b.bounds.right + 0.02f &&
                    a.bounds.bottom <= b.bounds.bottom + 0.02f
            SpatialRelationKind.CONTAINS ->
                b.bounds.left >= a.bounds.left - 0.02f &&
                    b.bounds.top >= a.bounds.top - 0.02f &&
                    b.bounds.right <= a.bounds.right + 0.02f &&
                    b.bounds.bottom <= a.bounds.bottom + 0.02f
        }

    private val OVERLAP_ALLOWED_RELATIONS = setOf(
        SpatialRelationKind.INSIDE,
        SpatialRelationKind.CONTAINS,
        SpatialRelationKind.OVERLAPS,
        SpatialRelationKind.BEHIND,
        SpatialRelationKind.IN_FRONT_OF,
    )
}

/**
 * Non-binary occupancy descriptor for a single spatial grid cell.
 * Tracks exact estimated coverage percentage, contributing objects, and contributing layers.
 */
data class SpatialCellOccupancy(
    val cellId: Int,
    val coverageFraction: Float, // 0f..1f (composited alpha-aware estimate)
    val objectIds: Set<String>,
    val layerIds: Set<String>,
    val elementCount: Int,
    val isTransparentOnly: Boolean,
) {
    val coveragePercent: Int
        get() = when {
            coverageFraction <= 0f && elementCount == 0 -> 0
            coverageFraction < 0.01f && elementCount > 0 -> 1
            else -> kotlin.math.round(coverageFraction * 100f).toInt().coerceIn(0, 100)
        }
    val isOccupied: Boolean get() = coverageFraction > 0.005f || elementCount > 0
}

/**
 * Real-geometry occupancy index derived from actual [StrokeElement]s across layers.
 * Supports incremental per-layer updates and object removal without scanning untouched layers.
 */
class SpatialOccupancyIndex(val spec: SpatialGridSpec) {

    private data class ElementEntry(
        val objectKey: String,
        val layerId: String,
        val elementId: String,
        val bounds: SpatialRect,
        val opacity: Float,
        val coverageByCell: Map<Int, Float>,
    )

    private val entriesByLayer = mutableMapOf<String, MutableList<ElementEntry>>()
    private val aggregatedCache = mutableMapOf<Int, SpatialCellOccupancy>()
    private var dirty = true

    fun rebuildFromProject(project: ProjectData, frameIndex: Int, includeBackgroundFill: Boolean = false) {
        entriesByLayer.clear()
        for (layer in project.layers) {
            if (!layer.isVisible) continue
            if (!includeBackgroundFill && layer.isBackgroundFill) continue
            updateLayerFrame(layer, frameIndex)
        }
        dirty = true
    }

    /**
     * Incrementally replaces occupancy contributions for a single layer at [frameIndex].
     */
    fun updateLayerFrame(layer: LayerData, frameIndex: Int) {
        val list = mutableListOf<ElementEntry>()
        val frame = layer.frames.getOrNull(frameIndex)
        if (layer.isVisible && frame != null) {
            for (el in frame.elements) {
                if (el.isEraser) continue
                val entry = buildEntry(layer, el) ?: continue
                list.add(entry)
            }
        }
        if (list.isEmpty()) entriesByLayer.remove(layer.id) else entriesByLayer[layer.id] = list
        dirty = true
    }

    fun removeLayer(layerId: String) {
        if (entriesByLayer.remove(layerId) != null) dirty = true
    }

    fun removeObject(objectKey: String) {
        var changed = false
        val iter = entriesByLayer.entries.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            val removed = e.value.removeAll { it.objectKey == objectKey || it.elementId == objectKey }
            if (removed) {
                changed = true
                if (e.value.isEmpty()) iter.remove()
            }
        }
        if (changed) dirty = true
    }

    fun occupancyForCell(cellId: Int): SpatialCellOccupancy? {
        ensureAggregated()
        return aggregatedCache[cellId]
    }

    fun allOccupiedCells(): Map<Int, SpatialCellOccupancy> {
        ensureAggregated()
        return aggregatedCache.toMap()
    }

    fun emptyCellIds(): List<Int> {
        ensureAggregated()
        return (1..spec.cellCount).filter { it !in aggregatedCache }
    }

    fun objectsInCell(cellId: Int): Set<String> = occupancyForCell(cellId)?.objectIds ?: emptySet()

    fun objectBounds(): Map<String, SpatialRect> {
        val out = mutableMapOf<String, SpatialRect>()
        for (layerEntries in entriesByLayer.values) {
            for (e in layerEntries) {
                val existing = out[e.objectKey]
                out[e.objectKey] = if (existing == null) e.bounds else existing.union(e.bounds)
            }
        }
        return out
    }

    private fun buildEntry(layer: LayerData, el: StrokeElement): ElementEntry? {
        val bounds = SpatialGridEngine.computeElementBounds(el) ?: return null
        val cells = SpatialGridEngine.cellsForBounds(spec, bounds)
        if (cells.isEmpty()) return null
        val effectiveOpacity = (el.opacity * layer.opacity).coerceIn(0f, 1f)
        if (effectiveOpacity <= 0.005f) return null
        val key = deriveObjectKey(layer, el)
        val cov = HashMap<Int, Float>(cells.size)
        for (cid in cells) {
            val cell = SpatialGridEngine.cellForId(spec, cid) ?: continue
            val c = SpatialGridEngine.estimateElementCellCoverage(el, bounds, cell.bounds) * layer.opacity
            if (c > 0.002f) cov[cid] = c.coerceIn(0f, 1f)
        }
        if (cov.isEmpty()) return null
        return ElementEntry(
            objectKey = key,
            layerId = layer.id,
            elementId = el.id,
            bounds = bounds,
            opacity = effectiveOpacity,
            coverageByCell = cov,
        )
    }

    private fun ensureAggregated() {
        if (!dirty) return
        aggregatedCache.clear()
        val covAccum = HashMap<Int, Float>() // stores remaining uncovered fraction (1 - alpha)
        val objsAccum = HashMap<Int, MutableSet<String>>()
        val layersAccum = HashMap<Int, MutableSet<String>>()
        val countAccum = HashMap<Int, Int>()
        val opaqueSeen = HashSet<Int>()

        for (layerEntries in entriesByLayer.values) {
            for (e in layerEntries) {
                for ((cid, cov) in e.coverageByCell) {
                    val rem = covAccum[cid] ?: 1f
                    // Source-over compositing approximation so overlapping elements never blindly double-count past 100%
                    covAccum[cid] = (rem * (1f - cov)).coerceIn(0f, 1f)
                    objsAccum.getOrPut(cid) { LinkedHashSet() }.add(e.objectKey)
                    layersAccum.getOrPut(cid) { LinkedHashSet() }.add(e.layerId)
                    countAccum[cid] = (countAccum[cid] ?: 0) + 1
                    if (e.opacity >= 0.92f) opaqueSeen.add(cid)
                }
            }
        }
        for ((cid, remaining) in covAccum) {
            val fraction = (1f - remaining).coerceIn(0f, 1f)
            if (fraction <= 0.002f && (countAccum[cid] ?: 0) == 0) continue
            aggregatedCache[cid] = SpatialCellOccupancy(
                cellId = cid,
                coverageFraction = fraction,
                objectIds = objsAccum[cid] ?: emptySet(),
                layerIds = layersAccum[cid] ?: emptySet(),
                elementCount = countAccum[cid] ?: 0,
                isTransparentOnly = cid !in opaqueSeen,
            )
        }
        dirty = false
    }

    companion object {
        fun deriveObjectKey(layer: LayerData, el: StrokeElement): String =
            el.characterId?.takeIf { it.isNotBlank() }?.let { cid ->
                val part = el.partId?.takeIf { it.isNotBlank() }
                if (part != null) "$cid:$part" else cid
            } ?: el.groupId?.takeIf { it.isNotBlank() }
                ?: el.label?.takeIf { it.isNotBlank() }
                ?: layer.name.ifBlank { layer.id }

        fun fromProject(
            project: ProjectData,
            frameIndex: Int,
            resolution: SpatialGridResolution = SpatialGridResolution.MEDIUM,
        ): SpatialOccupancyIndex {
            val spec = SpatialGridEngine.specFor(
                resolution,
                (project.aspectRatio * 1000f).toInt().coerceAtLeast(100),
                1000,
            )
            return SpatialOccupancyIndex(spec).apply { rebuildFromProject(project, frameIndex) }
        }
    }
}

/**
 * Generates a compact, token-budgeted spatial grid summary for the Native AI Artist prompt.
 * Never dumps the entire grid; reports only the active/focus region, key objects, and deltas.
 */
object SpatialContextFormatter {

    private val FINE_DETAIL_TOKENS = listOf(
        "eye", "face", "brow", "lip", "mouth", "hand", "finger",
        "lash", "hair", "detail", "expression", "weapon", "blade",
        "portrait", "jewel",
    )

    fun isFrameEmpty(project: ProjectData, frameIndex: Int): Boolean {
        return project.layers.none { layer ->
            layer.isVisible &&
                !layer.isBackgroundFill &&
                layer.frames.getOrNull(frameIndex)?.elements?.any { !it.isEraser } == true
        }
    }

    /**
     * Picks the spatial grid granularity matching the current stage:
     * - [SpatialGridResolution.FINE] (20x20) for zoomed regions, ink/shading/highlight/detail
     *   stages, or fine facial/hand/weapon features.
     * - [SpatialGridResolution.COARSE] (6x6) for broad background passes or empty-canvas
     *   layout blocking.
     * - [SpatialGridResolution.MEDIUM] (10x10) for general blocking and prop stages.
     */
    fun resolveAdaptiveGridResolution(
        stageRole: ArtistLayerRole? = null,
        stageTitle: String = "",
        inspectionMode: ArtistViewportMode = ArtistViewportMode.FULL_CANVAS,
        isFrameEmpty: Boolean = false,
    ): SpatialGridResolution {
        val normalizedTitle = stageTitle.lowercase(Locale.US)
        val hasFineDetailToken = normalizedTitle.isNotBlank() &&
            FINE_DETAIL_TOKENS.any { token -> normalizedTitle.contains(token) }
        val isFineRole = stageRole == ArtistLayerRole.LINE_ART ||
            stageRole == ArtistLayerRole.SHADING ||
            stageRole == ArtistLayerRole.HIGHLIGHTS ||
            stageRole == ArtistLayerRole.DETAILS

        return when {
            inspectionMode == ArtistViewportMode.ZOOM_REGION -> SpatialGridResolution.FINE
            isFineRole || hasFineDetailToken -> SpatialGridResolution.FINE
            stageRole == ArtistLayerRole.BACKGROUND || isFrameEmpty -> SpatialGridResolution.COARSE
            else -> SpatialGridResolution.MEDIUM
        }
    }

    fun buildSpatialContextSummary(
        project: ProjectData,
        frameIndex: Int,
        sceneModel: AiArtistSceneModel? = null,
        plan: SpatialScenePlan? = null,
        resolution: SpatialGridResolution = SpatialGridResolution.MEDIUM,
        focusCells: Collection<Int> = emptyList(),
        maxChars: Int = 520,
    ): String {
        val canvasW = (project.aspectRatio * 1000f).toInt().coerceAtLeast(100)
        val canvasH = 1000
        val spec = SpatialGridEngine.specFor(
            resolution,
            canvasW,
            canvasH,
        )
        val index = SpatialOccupancyIndex(spec).apply { rebuildFromProject(project, frameIndex) }
        val occupied = index.allOccupiedCells()
        val objBounds = index.objectBounds()

        val sb = StringBuilder()
        sb.append("SPATIAL_GRID(${spec.cols}x${spec.rows}, ${canvasW}x${canvasH}, id=1..${spec.cellCount}, norm=[0..1], F${frameIndex + 1}/${project.frameCount}): ")
        if (occupied.isEmpty()) {
            sb.append("canvas_empty")
        } else {
            val avgCov = (occupied.values.map { it.coverageFraction }.average() * 100.0).toInt()
            sb.append("occ=${occupied.size}/${spec.cellCount} avg=${avgCov}%")
        }

        if (focusCells.isNotEmpty()) {
            val validFocus = focusCells.filter { SpatialGridEngine.isValidCellId(spec, it) }.distinct().sorted()
            val focusDetails = validFocus.take(6).joinToString(",") { cid ->
                val occ = occupied[cid]
                val pct = occ?.coveragePercent ?: 0
                "${spec.formatCellId(cid)}:${pct}%"
            }
            if (focusDetails.isNotEmpty() && sb.length + focusDetails.length + 12 < maxChars) {
                sb.append(" | focus=[$focusDetails]")
            }
        }

        if (objBounds.isNotEmpty()) {
            val objPart = buildString {
                var shown = 0
                for ((key, rect) in objBounds.entries.take(8)) {
                    if (sb.length + length + 40 > maxChars) break
                    if (shown > 0) append("; ")
                    val cells = SpatialGridEngine.cellsForBounds(spec, rect)
                    append(key.take(18))
                    append("[")
                    append(SpatialGridEngine.formatRegionLabel(spec, cells, 3))
                    append("]")
                    append(String.format(Locale.US, "@(%.2f,%.2f)", rect.centerX, rect.centerY))
                    shown++
                }
            }
            if (objPart.isNotEmpty()) {
                sb.append(" | objs: $objPart")
            }
        }

        if (plan != null && sb.length + 60 < maxChars) {
            val planText = plan.toCompactPromptSummary(spec, maxChars = (maxChars - sb.length - 4).coerceAtLeast(40))
            if (planText.isNotBlank()) sb.append(" | $planText")
        }

        if (frameIndex > 0 && sb.length + 60 < maxChars) {
            val prevDelta = SpatialFrameTracker.summarizeFrameDelta(
                project = project,
                fromFrame = frameIndex - 1,
                toFrame = frameIndex,
                resolution = resolution,
                sceneModel = sceneModel,
                maxEntries = 3,
            )
            if (prevDelta.isNotBlank() && sb.length + prevDelta.length + 4 <= maxChars) {
                sb.append(" | $prevDelta")
            }
        }

        return if (sb.length > maxChars) sb.substring(0, maxChars - 3) + "..." else sb.toString()
    }
}
