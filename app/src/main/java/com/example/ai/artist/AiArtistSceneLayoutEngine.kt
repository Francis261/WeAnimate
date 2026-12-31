package com.example.ai.artist

import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * General-purpose scene composition, relative staging, depth scaling, z-order, and
 * collision-free overlap avoidance engine.
 *
 * Works identically for anime characters AND non-character objects (houses, cars, trees,
 * furniture, props, clouds, birds, rockets, lanterns) so the AI never has to guess
 * top-level `(x, y)` coordinates or accidentally stack sibling objects on top of each other.
 */
object AiArtistSceneLayoutEngine {

    private const val DEFAULT_MARGIN = 0.025f
    private const val DEFAULT_SPACING = 0.035f
    private const val DEFAULT_HORIZON_Y = 0.80f

    private val SKY_TOKENS = listOf("cloud", "bird", "sun", "moon", "star", "plane", "airplane", "balloon", "sky")
    private val SURFACE_LAYER_TOKENS = listOf(
        "floor", "ground", "table", "desk", "platform", "road", "street",
        "sidewalk", "stage", "shelf", "counter", "bench", "surface", "terrain",
    )

    data class SubjectBox(
        val layerId: String,
        val layerName: String,
        val bounds: NormalizedBounds,
        val isSky: Boolean,
    )

    data class StagedResult(
        val elements: List<StrokeElement>,
        val bounds: NormalizedBounds?,
        val appliedScale: Float,
        val resolvedFromOverlap: Boolean,
        val shrunkToFit: Boolean,
        val zOrderRefLayerId: String? = null,
        val insertBelowRef: Boolean = false,
        val summaryNote: String = "",
    )

    enum class DepthPlane(val scaleFactor: Float) {
        SKY(0.88f),
        FAR(0.72f),
        MIDGROUND(1.0f),
        FOREGROUND(1.12f);

        companion object {
            fun fromToken(raw: String): DepthPlane? = when (raw.trim().uppercase(Locale.US)) {
                "SKY", "AIR", "UPPER" -> SKY
                "FAR", "BACKGROUND_PROP", "BACK", "DISTANT", "BG_PROP" -> FAR
                "MID", "MIDGROUND", "MIDDLE", "NORMAL" -> MIDGROUND
                "FORE", "FOREGROUND", "FRONT", "CLOSE", "NEAR" -> FOREGROUND
                else -> null
            }
        }
    }

    /**
     * Infers the active supporting ground/surface Y coordinate from visible surface layers
     * or falls back to [DEFAULT_HORIZON_Y].
     */
    fun detectHorizonY(project: ProjectData, frameIndex: Int): Float {
        val surfaces = AiArtistAnchorEngine.collectLandmarks(project, frameIndex).filter { it.isSurface }
        val widest = surfaces.maxByOrNull { it.bounds.width }
        return widest?.bounds?.minY?.coerceIn(0.35f, 0.94f) ?: DEFAULT_HORIZON_Y
    }

    /**
     * Returns true if [raw] implies placing behind/in front where intentional depth layering applies.
     */
    fun isDepthRelation(raw: String): Boolean {
        val r = raw.trim().uppercase(Locale.US)
        return r == "BEHIND" || r == "BACK_OF" || r == "IN_FRONT_OF" || r == "IN_FRONT" || r == "FRONT_OF"
    }

    /**
     * Compact readout of occupied horizontal bands and open free slots on [frameIndex]
     * so even text-only models immediately see where space is open before placing objects.
     */
    fun buildLayoutPromptSummary(project: ProjectData, frameIndex: Int): String {
        val subjects = collectSubjectBoxes(project, frameIndex, excludeLayerName = "", excludeLayerId = "", skyOnly = false)
            .filterNot { it.isSky }
        if (subjects.isEmpty()) return ""
        val sorted = subjects.sortedBy { it.bounds.minX }
        val occupied = sorted.map { s ->
            "${s.layerName}[${fmt(s.bounds.minX)}..${fmt(s.bounds.maxX)}]"
        }
        val freeRanges = computeFreeHorizontalRanges(sorted.map { it.bounds }, minGap = 0.08f)
        val freeText = if (freeRanges.isEmpty()) "none wide" else freeRanges.joinToString(", ") { "${fmt(it.first)}..${fmt(it.second)}" }
        val horizon = detectHorizonY(project, frameIndex)
        return "SCENE LAYOUT (ground_y=${fmt(horizon)} — prefer placeRelation+relativeTo or depthPlane over guessing x,y):\n" +
            "- occupied: ${occupied.joinToString(" | ")}\n" +
            "- open_x_slots: [$freeText]"
    }

    /**
     * Stages [elements] cleanly relative to sibling objects/layers, applies optional depth
     * scaling & z-order target, avoids overlapping sibling subjects, snaps to surface when
     * requested, and keeps the final bounds inside safe canvas margins.
     */
    fun stageElements(
        elements: List<StrokeElement>,
        project: ProjectData,
        frameIndex: Int,
        layerName: String,
        existingLayerId: String = "",
        placeRelation: String = "",
        relativeTo: String = "",
        depthPlaneRaw: String = "",
        spacingRaw: Float = DEFAULT_SPACING,
        snapToSurface: Boolean = false,
        avoidOverlap: Boolean = true,
        allowOverlap: Boolean = false,
        isSkyHint: Boolean = false,
        margin: Float = DEFAULT_MARGIN,
    ): StagedResult {
        if (elements.isEmpty()) {
            return StagedResult(elements, null, 1f, false, false)
        }
        val relation = placeRelation.trim().uppercase(Locale.US)
        val depthPlane = DepthPlane.fromToken(depthPlaneRaw)
        val spacing = spacingRaw.takeIf { it.isFinite() && it >= 0f }?.coerceIn(0f, 0.25f) ?: DEFAULT_SPACING
        val isSky = isSkyHint ||
            depthPlane == DepthPlane.SKY ||
            relation.startsWith("SKY") ||
            isSkyName(layerName)

        // Check reference target (layer union box or named landmark)
        val refBox = if (relativeTo.isNotBlank()) {
            findReferenceBox(project, frameIndex, relativeTo, excludeLayerName = layerName)
        } else null

        val hasExplicitPlacement = relation.isNotBlank() || refBox != null || depthPlane != null
        val wantOverlapCheck = avoidOverlap && !allowOverlap && !isDepthRelation(relation) &&
            relation != "ABOVE" && relation != "BELOW"

        // Determine depth scaling (only when caller requests a depth plane or behind/in-front relation)
        val depthScale = when {
            depthPlane != null -> depthPlane.scaleFactor
            relation == "BEHIND" || relation == "BACK_OF" -> DepthPlane.FAR.scaleFactor
            relation == "IN_FRONT_OF" || relation == "IN_FRONT" || relation == "FRONT_OF" -> DepthPlane.FOREGROUND.scaleFactor
            else -> 1.0f
        }

        var working = elements
        var appliedScale = 1.0f
        if (abs(depthScale - 1.0f) > 0.01f) {
            unionBounds(working)?.let { b ->
                working = scaleElements(working, b.centerX, b.maxY, depthScale)
                appliedScale = depthScale
            }
        }

        val obstacles = collectSubjectBoxes(
            project = project,
            frameIndex = frameIndex,
            excludeLayerName = layerName,
            excludeLayerId = existingLayerId,
            skyOnly = isSky,
        ).filter { it.isSky == isSky }

        val landmarks = AiArtistAnchorEngine.collectLandmarks(project, frameIndex)
        val horizonY = detectHorizonY(project, frameIndex)

        val curBounds0 = unionBounds(working)
            ?: return StagedResult(working, null, appliedScale, false, false)

        val halfW0 = curBounds0.width * 0.5f
        val halfH0 = curBounds0.height * 0.5f
        var desiredCx = curBounds0.centerX
        var desiredMaxY = curBounds0.maxY
        var desiredMinY = curBounds0.minY
        var alignByTop = false
        var zOrderRefLayerId: String? = null
        var insertBelowRef = false
        val notes = mutableListOf<String>()

        if (relation.isNotBlank()) {
            when (relation) {
                "LEFT_OF" -> {
                    val ref = refBox?.bounds ?: unionBoundsOf(obstacles.map { it.bounds })
                    if (ref != null) {
                        desiredCx = ref.minX - spacing - halfW0
                        desiredMaxY = ref.maxY
                        notes += "LEFT_OF(${refBox?.layerName ?: "scene"})"
                    } else {
                        desiredCx = 0.25f
                    }
                }
                "RIGHT_OF" -> {
                    val ref = refBox?.bounds ?: unionBoundsOf(obstacles.map { it.bounds })
                    if (ref != null) {
                        desiredCx = ref.maxX + spacing + halfW0
                        desiredMaxY = ref.maxY
                        notes += "RIGHT_OF(${refBox?.layerName ?: "scene"})"
                    } else {
                        desiredCx = 0.75f
                    }
                }
                "NEXT_TO", "BESIDE" -> {
                    val ref = refBox?.bounds ?: unionBoundsOf(obstacles.map { it.bounds })
                    if (ref != null) {
                        val rightCx = ref.maxX + spacing + halfW0
                        val leftCx = ref.minX - spacing - halfW0
                        val rightFits = rightCx + halfW0 <= 1f - margin
                        val leftFits = leftCx - halfW0 >= margin
                        val rightFree = freeRoomScore(rightCx, halfW0, ref.minY..ref.maxY, obstacles.map { it.bounds }, margin)
                        val leftFree = freeRoomScore(leftCx, halfW0, ref.minY..ref.maxY, obstacles.map { it.bounds }, margin)
                        desiredCx = when {
                            rightFits && !leftFits -> rightCx
                            leftFits && !rightFits -> leftCx
                            rightFree >= leftFree -> rightCx
                            else -> leftCx
                        }
                        desiredMaxY = ref.maxY
                        notes += "NEXT_TO(${refBox?.layerName ?: "scene"})"
                    }
                }
                "BEHIND", "BACK_OF" -> {
                    val ref = refBox?.bounds
                    if (ref != null) {
                        // Subtle lateral peek so a behind-object reads clearly instead of disappearing straight behind ref
                        val peekRight = (1f - margin - ref.maxX) >= (ref.minX - margin)
                        val offset = ref.width * 0.42f * if (peekRight) 1f else -1f
                        desiredCx = (ref.centerX + offset).coerceIn(margin + halfW0, (1f - margin - halfW0).coerceAtLeast(margin + halfW0))
                        desiredMaxY = (ref.maxY - 0.035f).coerceIn(0.25f, horizonY)
                        zOrderRefLayerId = refBox.layerId
                        insertBelowRef = true
                        notes += "BEHIND(${refBox.layerName})"
                    } else {
                        desiredMaxY = (horizonY - 0.04f).coerceAtLeast(0.30f)
                        insertBelowRef = true
                    }
                }
                "IN_FRONT_OF", "IN_FRONT", "FRONT_OF" -> {
                    val ref = refBox?.bounds
                    if (ref != null) {
                        desiredCx = ref.centerX
                        desiredMaxY = (ref.maxY + 0.025f).coerceAtMost(1f - margin)
                        zOrderRefLayerId = refBox.layerId
                        insertBelowRef = false
                        notes += "IN_FRONT_OF(${refBox.layerName})"
                    } else {
                        desiredMaxY = (horizonY + 0.04f).coerceAtMost(1f - margin)
                    }
                }
                "ABOVE" -> {
                    val ref = refBox?.bounds
                    if (ref != null) {
                        desiredCx = ref.centerX
                        desiredMaxY = ref.minY - spacing
                        notes += "ABOVE(${refBox.layerName})"
                    }
                }
                "BELOW" -> {
                    val ref = refBox?.bounds
                    if (ref != null) {
                        desiredCx = ref.centerX
                        desiredMinY = ref.maxY + spacing
                        alignByTop = true
                        notes += "BELOW(${refBox.layerName})"
                    }
                }
                "FAR_LEFT" -> {
                    desiredCx = margin + halfW0 + 0.04f
                    notes += "FAR_LEFT"
                }
                "FAR_RIGHT" -> {
                    desiredCx = 1f - margin - halfW0 - 0.04f
                    notes += "FAR_RIGHT"
                }
                "CENTER_STAGE", "CENTER" -> {
                    desiredCx = 0.50f
                    notes += "CENTER_STAGE"
                }
                "SKY_LEFT" -> {
                    desiredCx = 0.22f
                    desiredMinY = 0.07f
                    alignByTop = true
                    notes += "SKY_LEFT"
                }
                "SKY_CENTER" -> {
                    desiredCx = 0.50f
                    desiredMinY = 0.06f
                    alignByTop = true
                    notes += "SKY_CENTER"
                }
                "SKY_RIGHT" -> {
                    desiredCx = 0.78f
                    desiredMinY = 0.08f
                    alignByTop = true
                    notes += "SKY_RIGHT"
                }
            }
        }

        // Apply initial vertical placement & optional surface snap
        var dy = if (alignByTop) {
            desiredMinY - curBounds0.minY
        } else if (hasExplicitPlacement && !isSky) {
            desiredMaxY - curBounds0.maxY
        } else {
            0f
        }
        working = translateElements(working, desiredCx - curBounds0.centerX, dy)

        // Snap bottom edge onto nearest supporting surface (unless intentionally placed in sky / above / behind depth offset)
        if ((snapToSurface || (!isSky && relation in setOf("LEFT_OF", "RIGHT_OF", "NEXT_TO", "BESIDE", "FAR_LEFT", "FAR_RIGHT", "CENTER_STAGE"))) &&
            !isSky && relation != "ABOVE" && relation != "BELOW" && !isDepthRelation(relation)
        ) {
            unionBounds(working)?.let { b ->
                val surfaceY = AiArtistAnchorEngine.findNearestSurfaceY(b, landmarks, excludeKey = layerName)
                if (surfaceY != null && (snapToSurface || abs(surfaceY - b.maxY) > 0.002f)) {
                    working = translateElements(working, 0f, surfaceY - b.maxY)
                }
            }
        }

        // Overlap resolution across sibling subjects on the same ground plane
        // (slides cleanly horizontally; scales down only if crowded!)
        var resolvedFromOverlap = false
        var shrunkToFit = false
        if (wantOverlapCheck && obstacles.isNotEmpty()) {
            val curPreCheck = unionBounds(working)!!
            val obsBoxes = obstacles.map { it.bounds }.filter { obs ->
                // Ignore background-plane objects resting higher up behind the active ground line
                isSky || obs.maxY >= curPreCheck.maxY - 0.025f
            }
            val preferredRight: Boolean? = when (relation) {
                "RIGHT_OF" -> true
                "LEFT_OF" -> false
                else -> null
            }
            var b = curPreCheck
            if (obsBoxes.isNotEmpty() && hasMeaningfulOverlap(b, obsBoxes)) {
                val bestX = findNonOverlappingCenterX(
                    desiredCx = b.centerX,
                    halfW = b.width * 0.5f,
                    minY = b.minY,
                    maxY = b.maxY,
                    obstacles = obsBoxes,
                    spacing = spacing,
                    margin = margin,
                    preferredRightOf = preferredRight?.let { refBox?.bounds?.centerX },
                    preferRight = preferredRight ?: true,
                )
                if (bestX != null) {
                    working = translateElements(working, bestX - b.centerX, 0f)
                    resolvedFromOverlap = true
                    notes += "shifted_clear"
                } else {
                    // Crowded frame: try graceful shrink factors until everything fits side-by-side cleanly!
                    for (shrink in listOf(0.86f, 0.74f, 0.64f, 0.55f)) {
                        val candidate = scaleElements(working, b.centerX, b.maxY, shrink)
                        val cb = unionBounds(candidate) ?: continue
                        val fitX = findNonOverlappingCenterX(
                            desiredCx = cb.centerX,
                            halfW = cb.width * 0.5f,
                            minY = cb.minY,
                            maxY = cb.maxY,
                            obstacles = obsBoxes,
                            spacing = (spacing * 0.75f).coerceAtLeast(0.015f),
                            margin = margin,
                            preferredRightOf = preferredRight?.let { refBox?.bounds?.centerX },
                            preferRight = preferredRight ?: true,
                        )
                        if (fitX != null) {
                            working = translateElements(candidate, fitX - cb.centerX, 0f)
                            appliedScale *= shrink
                            resolvedFromOverlap = true
                            shrunkToFit = true
                            notes += "auto_fit(${fmt(appliedScale)}x)"
                            break
                        }
                    }
                    // Final fallback: nudge toward the widest open horizontal slot, or minimum-overlap X if packed tight
                    if (!resolvedFromOverlap) {
                        val slots = computeFreeHorizontalRanges(obsBoxes, minGap = 0.01f, margin = margin)
                        val widest = slots.maxByOrNull { it.second - it.first }
                        if (widest != null && (widest.second - widest.first) >= 0.06f) {
                            val slotCenter = (widest.first + widest.second) * 0.5f
                            val slotW = (widest.second - widest.first - 0.01f).coerceAtLeast(0.05f)
                            val shrink = (slotW / b.width.coerceAtLeast(0.01f)).coerceIn(0.45f, 1.0f)
                            if (shrink < 0.96f) {
                                working = scaleElements(working, b.centerX, b.maxY, shrink)
                                appliedScale *= shrink
                                shrunkToFit = true
                            }
                            b = unionBounds(working)!!
                            working = translateElements(working, slotCenter - b.centerX, 0f)
                            resolvedFromOverlap = true
                            notes += "fitted_slot"
                        } else {
                            // Completely crowded row: shrink modestly and pick X minimizing total overlap
                            val shrink = 0.65f
                            working = scaleElements(working, b.centerX, b.maxY, shrink)
                            appliedScale *= shrink
                            shrunkToFit = true
                            b = unionBounds(working)!!
                            val hw = b.width * 0.5f
                            val lo = (margin + hw).coerceAtMost(0.5f)
                            val hi = (1f - margin - hw).coerceAtLeast(0.5f)
                            val steps = 16
                            val bestCx = (0..steps).map { lo + (hi - lo) * (it.toFloat() / steps) }.minByOrNull { cx ->
                                val cand = NormalizedBounds(cx - hw, b.minY, cx + hw, b.maxY)
                                obsBoxes.sumOf { obs ->
                                    val ox = (min(cand.maxX, obs.maxX) - max(cand.minX, obs.minX)).coerceAtLeast(0f)
                                    val oy = (min(cand.maxY, obs.maxY) - max(cand.minY, obs.minY)).coerceAtLeast(0f)
                                    (ox * oy).toDouble()
                                }
                            } ?: b.centerX
                            working = translateElements(working, bestCx - b.centerX, 0f)
                            resolvedFromOverlap = true
                            notes += "packed_min_overlap"
                        }
                    }
                }
            }
        }

        // Safe-frame clamp so objects never clip off left/right/top/bottom edges
        unionBounds(working)?.let { b ->
            var clampDx = 0f
            var clampDy = 0f
            if (b.width < 1f - margin * 2f) {
                if (b.minX < margin) clampDx = margin - b.minX
                else if (b.maxX > 1f - margin) clampDx = (1f - margin) - b.maxX
            }
            if (b.height < 1f - margin * 2f) {
                if (b.minY < margin) clampDy = margin - b.minY
                else if (b.maxY > 1f - margin) clampDy = (1f - margin) - b.maxY
            }
            if (abs(clampDx) > 0.0005f || abs(clampDy) > 0.0005f) {
                working = translateElements(working, clampDx, clampDy)
            }
        }

        // Re-snap vertically after any auto-shrink so feet/wheels stay perfectly flush on the ground!
        if (shrunkToFit && !isSky && (snapToSurface || relation in setOf("LEFT_OF", "RIGHT_OF", "NEXT_TO", "BESIDE"))) {
            unionBounds(working)?.let { b ->
                AiArtistAnchorEngine.findNearestSurfaceY(b, landmarks, excludeKey = layerName)?.let { surfY ->
                    working = translateElements(working, 0f, surfY - b.maxY)
                }
            }
        }

        // Keep explicit BEHIND / IN_FRONT_OF depth ordering even if no refBox was resolved
        if (depthPlane == DepthPlane.FAR && zOrderRefLayerId == null && obstacles.isNotEmpty()) {
            zOrderRefLayerId = obstacles.first().layerId
            insertBelowRef = true
        }

        val finalBounds = unionBounds(working)
        return StagedResult(
            elements = working,
            bounds = finalBounds,
            appliedScale = appliedScale,
            resolvedFromOverlap = resolvedFromOverlap,
            shrunkToFit = shrunkToFit,
            zOrderRefLayerId = zOrderRefLayerId,
            insertBelowRef = insertBelowRef,
            summaryNote = notes.joinToString(", "),
        )
    }

    /**
     * Reorders [movingLayerId] directly below (never below backdrops!) or above [refLayerId].
     */
    fun reorderLayerRelative(
        layers: List<LayerData>,
        movingLayerId: String,
        refLayerId: String,
        insertBelow: Boolean,
    ): List<LayerData> {
        val fromIdx = layers.indexOfFirst { it.id == movingLayerId }
        val refIdx = layers.indexOfFirst { it.id == refLayerId }
        if (fromIdx < 0 || refIdx < 0 || fromIdx == refIdx) return layers
        val mutable = layers.toMutableList()
        val moving = mutable.removeAt(fromIdx)
        val newRefIdx = mutable.indexOfFirst { it.id == refLayerId }
        if (newRefIdx < 0) return layers
        val minNonBackdrop = mutable.indexOfFirst { !AiArtistQualityPolicy.isBackdropLayerName(it.name) }
            .takeIf { it >= 0 } ?: 0
        val targetIdx = if (insertBelow) {
            newRefIdx.coerceAtLeast(minNonBackdrop)
        } else {
            (newRefIdx + 1).coerceAtMost(mutable.size)
        }
        mutable.add(targetIdx, moving)
        return mutable
    }

    fun collectSubjectBoxes(
        project: ProjectData,
        frameIndex: Int,
        excludeLayerName: String,
        excludeLayerId: String,
        skyOnly: Boolean = false,
    ): List<SubjectBox> {
        val out = mutableListOf<SubjectBox>()
        project.layers.forEach { layer ->
            if (!layer.isVisible) return@forEach
            if (excludeLayerId.isNotBlank() && layer.id == excludeLayerId) return@forEach
            if (excludeLayerName.isNotBlank() && layer.name.equals(excludeLayerName, ignoreCase = true)) return@forEach
            if (AiArtistQualityPolicy.isBackdropLayerName(layer.name)) return@forEach
            val els = layer.frames.getOrNull(frameIndex)?.elements.orEmpty()
                .filter { !it.isHidden && !it.isEraser && it.points.isNotEmpty() }
            if (els.isEmpty()) return@forEach
            val box = unionBounds(els) ?: return@forEach
            // Ignore wide flat ground/road/table surfaces and full-canvas washes
            val isSurfaceName = SURFACE_LAYER_TOKENS.any { it in layer.name.lowercase(Locale.US) }
            val isWideFloor = box.width >= 0.72f && box.minY >= 0.55f
            val isFullCanvas = box.width >= 0.85f && box.height >= 0.75f
            if (isSurfaceName || isWideFloor || isFullCanvas) return@forEach
            val isSky = isSkyName(layer.name) || box.maxY < 0.40f
            if (skyOnly && !isSky) return@forEach
            out += SubjectBox(layer.id, layer.name, box, isSky)
        }
        return out
    }

    fun findReferenceBox(
        project: ProjectData,
        frameIndex: Int,
        relativeTo: String,
        excludeLayerName: String = "",
    ): SubjectBox? {
        val q = relativeTo.trim().lowercase(Locale.US)
        if (q.isEmpty()) return null
        if (q == "canvas" || q == "frame" || q == "screen") {
            return SubjectBox("", "Canvas", NormalizedBounds(0f, 0f, 1f, 1f), isSky = false)
        }
        val candidates = project.layers.filter {
            it.isVisible && (excludeLayerName.isBlank() || !it.name.equals(excludeLayerName, ignoreCase = true))
        }
        val exactLayer = candidates.lastOrNull { it.name.equals(q, ignoreCase = true) }
            ?: candidates.lastOrNull { it.name.lowercase(Locale.US).contains(q) }
        if (exactLayer != null) {
            val els = exactLayer.frames.getOrNull(frameIndex)?.elements.orEmpty()
                .filter { !it.isHidden && !it.isEraser && it.points.isNotEmpty() }
            unionBounds(els)?.let { b ->
                return SubjectBox(exactLayer.id, exactLayer.name, b, isSkyName(exactLayer.name))
            }
        }
        AiArtistAnchorEngine.findLandmark(relativeTo, AiArtistAnchorEngine.collectLandmarks(project, frameIndex))?.let { lm ->
            return SubjectBox(lm.layerId, lm.key, lm.bounds, isSkyName(lm.layerName))
        }
        return null
    }

    internal fun computeFreeHorizontalRanges(
        occupied: List<NormalizedBounds>,
        minGap: Float = 0.05f,
        margin: Float = DEFAULT_MARGIN,
    ): List<Pair<Float, Float>> {
        if (occupied.isEmpty()) return listOf(margin to (1f - margin))
        val intervals = occupied.map { it.minX.coerceIn(margin, 1f - margin) to it.maxX.coerceIn(margin, 1f - margin) }
            .sortedBy { it.first }
        val merged = mutableListOf<Pair<Float, Float>>()
        intervals.forEach { (s, e) ->
            if (merged.isEmpty() || s > merged.last().second) {
                merged += s to e
            } else {
                val prev = merged.removeAt(merged.lastIndex)
                merged += prev.first to max(prev.second, e)
            }
        }
        val free = mutableListOf<Pair<Float, Float>>()
        var cursor = margin
        merged.forEach { (s, e) ->
            if (s - cursor >= minGap) free += cursor to s
            cursor = max(cursor, e)
        }
        if ((1f - margin) - cursor >= minGap) free += cursor to (1f - margin)
        return free
    }

    private fun findNonOverlappingCenterX(
        desiredCx: Float,
        halfW: Float,
        minY: Float,
        maxY: Float,
        obstacles: List<NormalizedBounds>,
        spacing: Float,
        margin: Float,
        preferredRightOf: Float? = null,
        preferRight: Boolean = true,
    ): Float? {
        val lo = margin + halfW
        val hi = 1f - margin - halfW
        if (lo > hi) return null
        val candidates = mutableListOf<Float>()
        candidates += desiredCx.coerceIn(lo, hi)
        obstacles.forEach { obs ->
            if (verticalOverlapRatio(minY, maxY, obs.minY, obs.maxY) > 0.15f) {
                candidates += obs.minX - spacing - halfW
                candidates += obs.maxX + spacing + halfW
            }
        }
        // Also try midpoints of open horizontal intervals
        computeFreeHorizontalRanges(obstacles, minGap = halfW * 2f, margin = margin).forEach { (s, e) ->
            candidates += (s + e) * 0.5f
        }
        return candidates
            .filter { it in lo..hi }
            .filter { cx ->
                val test = NormalizedBounds(cx - halfW, minY, cx + halfW, maxY)
                obstacles.none { obs -> boxesOverlap(test, obs, pad = spacing * 0.45f) }
            }
            .minByOrNull { cx ->
                val sidePenalty = if (preferredRightOf != null) {
                    val onWrongSide = if (preferRight) cx < preferredRightOf else cx > preferredRightOf
                    if (onWrongSide) 0.55f else 0f
                } else 0f
                abs(cx - desiredCx) + sidePenalty
            }
    }

    private fun hasMeaningfulOverlap(candidate: NormalizedBounds, obstacles: List<NormalizedBounds>): Boolean =
        obstacles.any { boxesOverlap(candidate, it, pad = 0.004f) }

    private fun boxesOverlap(a: NormalizedBounds, b: NormalizedBounds, pad: Float = 0f): Boolean {
        val ox = min(a.maxX + pad, b.maxX) - max(a.minX - pad, b.minX)
        val oy = min(a.maxY, b.maxY) - max(a.minY, b.minY)
        if (ox <= 0f || oy <= 0f) return false
        val minW = min(a.width, b.width).coerceAtLeast(0.01f)
        val minH = min(a.height, b.height).coerceAtLeast(0.01f)
        return (ox / minW) > 0.08f && (oy / minH) > 0.15f
    }

    private fun verticalOverlapRatio(aMinY: Float, aMaxY: Float, bMinY: Float, bMaxY: Float): Float {
        val oy = min(aMaxY, bMaxY) - max(aMinY, bMinY)
        if (oy <= 0f) return 0f
        val minH = min(aMaxY - aMinY, bMaxY - bMinY).coerceAtLeast(0.01f)
        return oy / minH
    }

    private fun freeRoomScore(
        cx: Float,
        halfW: Float,
        yRange: ClosedFloatingPointRange<Float>,
        obstacles: List<NormalizedBounds>,
        margin: Float,
    ): Float {
        val test = NormalizedBounds(cx - halfW, yRange.start, cx + halfW, yRange.endInclusive)
        if (test.minX < margin || test.maxX > 1f - margin) return -1f
        val penalty = obstacles.count { boxesOverlap(test, it, pad = 0.01f) } * 2f
        val edgeRoom = min(test.minX - margin, (1f - margin) - test.maxX)
        return edgeRoom - penalty
    }

    fun unionBounds(elements: List<StrokeElement>): NormalizedBounds? {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        elements.forEach { el ->
            val b = AiArtistAnchorEngine.elementBounds(el) ?: return@forEach
            if (b.minX < minX) minX = b.minX
            if (b.minY < minY) minY = b.minY
            if (b.maxX > maxX) maxX = b.maxX
            if (b.maxY > maxY) maxY = b.maxY
        }
        return if (minX.isFinite() && maxX.isFinite()) NormalizedBounds(minX, minY, maxX, maxY) else null
    }

    private fun unionBoundsOf(boxes: List<NormalizedBounds>): NormalizedBounds? {
        if (boxes.isEmpty()) return null
        return NormalizedBounds(
            boxes.minOf { it.minX },
            boxes.minOf { it.minY },
            boxes.maxOf { it.maxX },
            boxes.maxOf { it.maxY },
        )
    }

    fun translateElements(elements: List<StrokeElement>, dx: Float, dy: Float): List<StrokeElement> {
        if (abs(dx) < 1e-5f && abs(dy) < 1e-5f) return elements
        return elements.map { AiArtistAnchorEngine.translateElement(it, dx, dy) }
    }

    fun scaleElements(
        elements: List<StrokeElement>,
        pivotX: Float,
        pivotY: Float,
        factor: Float,
    ): List<StrokeElement> {
        if (abs(factor - 1f) < 0.005f) return elements
        return elements.map { el ->
            val scaledPts = el.points.map { p ->
                p.copy(
                    x = (pivotX + (p.x - pivotX) * factor).coerceIn(0f, 1f),
                    y = (pivotY + (p.y - pivotY) * factor).coerceIn(0f, 1f),
                    inHandleX = p.inHandleX?.let { pivotX + (it - pivotX) * factor },
                    inHandleY = p.inHandleY?.let { pivotY + (it - pivotY) * factor },
                    outHandleX = p.outHandleX?.let { pivotX + (it - pivotX) * factor },
                    outHandleY = p.outHandleY?.let { pivotY + (it - pivotY) * factor },
                )
            }
            el.copy(
                points = scaledPts,
                strokeWidthNorm = (el.strokeWidthNorm * factor).coerceIn(0.0012f, 0.04f),
            )
        }
    }

    private fun isSkyName(name: String): Boolean {
        val low = name.lowercase(Locale.US)
        return SKY_TOKENS.any { it in low }
    }

    private fun fmt(v: Float): String = String.format(Locale.US, "%.2f", v)
}
