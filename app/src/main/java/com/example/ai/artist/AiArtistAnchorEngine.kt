package com.example.ai.artist

import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * General-purpose landmark, anchor attachment, mirror symmetry, and surface-snapping engine.
 *
 * Works identically for **characters** (eyes, hair, neck, shoulders, hats, props in hands) AND
 * **non-character objects** (car wheels/headlights/windows, house roofs/doors/windows, tree
 * canopies on trunks, bird wings, sword guards, grounded props, etc.) so the AI never has to
 * guess raw `(x, y)` decimal coordinates.
 */
object AiArtistAnchorEngine {

    private val SURFACE_LAYER_TOKENS = listOf(
        "floor", "ground", "table", "desk", "platform", "road", "street",
        "sidewalk", "stage", "shelf", "counter", "bench", "surface", "terrain",
    )

    private val SURFACE_LABEL_TOKENS = listOf(
        "tabletop", "table_top", "surface", "floor", "ground", "road", "platform", "seat", "desk_top",
    )

    data class LandmarkEntry(
        val key: String,
        val layerId: String,
        val layerName: String,
        val bounds: NormalizedBounds,
        val isSurface: Boolean,
    ) {
        val centerX: Float get() = bounds.centerX
        val centerY: Float get() = bounds.centerY
    }

    /**
     * Collects all named visible element bounds on [frameIndex] plus any [extraElements]
     * already created earlier inside the same tool batch.
     */
    fun collectLandmarks(
        project: ProjectData,
        frameIndex: Int,
        extraElements: List<StrokeElement> = emptyList(),
        extraLayerName: String = "",
        extraLayerId: String = "",
    ): List<LandmarkEntry> {
        val out = mutableListOf<LandmarkEntry>()
        project.layers.forEach { layer ->
            if (!layer.isVisible) return@forEach
            val layerIsSurface = isSurfaceToken(layer.name)
            val els = layer.frames.getOrNull(frameIndex)?.elements.orEmpty()
            els.forEach { el ->
                if (el.isHidden || el.isEraser || el.points.isEmpty()) return@forEach
                val key = el.label?.takeIf { it.isNotBlank() } ?: el.partId?.takeIf { it.isNotBlank() } ?: return@forEach
                val b = elementBounds(el) ?: return@forEach
                out += LandmarkEntry(
                    key = key,
                    layerId = layer.id,
                    layerName = layer.name,
                    bounds = b,
                    isSurface = layerIsSurface || isSurfaceLabel(key),
                )
            }
        }
        val extraLayerIsSurface = isSurfaceToken(extraLayerName)
        extraElements.forEach { el ->
            if (el.isHidden || el.isEraser || el.points.isEmpty()) return@forEach
            val key = el.label?.takeIf { it.isNotBlank() } ?: el.partId?.takeIf { it.isNotBlank() } ?: return@forEach
            val b = elementBounds(el) ?: return@forEach
            out += LandmarkEntry(
                key = key,
                layerId = extraLayerId,
                layerName = extraLayerName,
                bounds = b,
                isSurface = extraLayerIsSurface || isSurfaceLabel(key),
            )
        }
        return out
    }

    /**
     * Compact, token-light measured landmark map injected into every artist step so even
     * text-only models (or when vision is temporarily unavailable) know exact object bounds.
     */
    fun buildLandmarkPromptSummary(
        project: ProjectData,
        frameIndex: Int,
        maxItems: Int = 18,
    ): String {
        val all = collectLandmarks(project, frameIndex)
        if (all.isEmpty()) return ""
        // Prefer latest unique keys, prioritizing surfaces and large structural parts first.
        val deduped = LinkedHashMap<String, LandmarkEntry>()
        all.forEach { deduped[it.key.lowercase(Locale.US)] = it }
        val sorted = deduped.values.sortedWith(
            compareByDescending<LandmarkEntry> { it.isSurface }
                .thenByDescending { it.bounds.width * it.bounds.height }
        ).take(maxItems)
        val lines = sorted.map { l ->
            val b = l.bounds
            val tag = if (l.isSurface) " surface_y=${fmt(b.minY)}" else ""
            "- ${l.key} [x=${fmt(b.minX)}..${fmt(b.maxX)} y=${fmt(b.minY)}..${fmt(b.maxY)}] c=(${fmt(b.centerX)},${fmt(b.centerY)})$tag"
        }
        return "LANDMARKS (measured [0..1] — prefer attachTo+anchor or mirrorX=true over guessing x,y):\n" +
            lines.joinToString("\n")
    }

    /**
     * Finds a landmark by exact match, case-insensitive match, or substring match.
     */
    fun findLandmark(
        attachTo: String,
        landmarks: List<LandmarkEntry>,
    ): LandmarkEntry? {
        val q = attachTo.trim().lowercase(Locale.US)
        if (q.isEmpty()) return null
        if (q == "canvas" || q == "frame" || q == "screen") {
            return LandmarkEntry("canvas", "", "Canvas", NormalizedBounds(0f, 0f, 1f, 1f), isSurface = false)
        }
        landmarks.lastOrNull { it.key.equals(q, ignoreCase = true) }?.let { return it }
        landmarks.lastOrNull { it.key.lowercase(Locale.US).contains(q) }?.let { return it }
        landmarks.lastOrNull { it.layerName.equals(q, ignoreCase = true) }?.let { return it }
        // Aggregate matching layer elements into a single union box when attachTo names a layer.
        val layerMatches = landmarks.filter { it.layerName.lowercase(Locale.US).contains(q) }
        if (layerMatches.isNotEmpty()) {
            return LandmarkEntry(
                key = layerMatches.first().layerName,
                layerId = layerMatches.first().layerId,
                layerName = layerMatches.first().layerName,
                bounds = unionBounds(layerMatches.map { it.bounds }),
                isSurface = layerMatches.any { it.isSurface },
            )
        }
        return null
    }

    /**
     * Resolves the nearest horizontal supporting surface `y` underneath [elBounds].
     */
    fun findNearestSurfaceY(
        elBounds: NormalizedBounds,
        landmarks: List<LandmarkEntry>,
        excludeKey: String = "",
    ): Float? {
        val cx = elBounds.centerX
        val candidates = landmarks.filter { l ->
            l.isSurface &&
                (excludeKey.isBlank() || !l.key.equals(excludeKey, ignoreCase = true)) &&
                cx in (l.bounds.minX - 0.08f)..(l.bounds.maxX + 0.08f) &&
                l.bounds.minY >= elBounds.minY - 0.02f
        }
        return candidates.minByOrNull { abs(it.bounds.minY - elBounds.maxY) }?.bounds?.minY
            ?: landmarks.firstOrNull { it.isSurface && (excludeKey.isBlank() || !it.key.equals(excludeKey, ignoreCase = true)) }?.bounds?.minY
    }

    /**
     * Computes exact `(anchorX, anchorY)` and placement alignment mode for any named [anchor]
     * inside/around [parentBounds]. Works for both characters and general objects.
     */
    fun resolveAnchorPoint(
        anchorRaw: String,
        parentBounds: NormalizedBounds,
        offsetXNorm: Float = 0f,
        offsetYNorm: Float = 0f,
    ): AnchorTarget {
        val a = anchorRaw.trim().uppercase(Locale.US).ifBlank { "CENTER" }
        val b = parentBounds
        val w = b.width.coerceAtLeast(0.01f)
        val h = b.height.coerceAtLeast(0.01f)

        val (bx, by, align) = when (a) {
            // Universal spatial anchors (vehicles, buildings, nature, props, characters)
            "TOP", "ABOVE", "ROOF", "CANOPY" -> Triple(b.centerX, b.minY, AnchorAlign.CENTER_X_BOTTOM_Y)
            "ON_TOP", "FLUSH_TOP", "HAT", "CROWN_TOP" -> Triple(b.centerX, b.minY, AnchorAlign.CENTER_X_BOTTOM_Y)
            "BOTTOM", "BASE", "FOOT", "WHEELS", "ROOTS" -> Triple(b.centerX, b.maxY, AnchorAlign.CENTER_X_BOTTOM_Y)
            "BELOW", "UNDER", "HANGING", "TASSEL" -> Triple(b.centerX, b.maxY, AnchorAlign.CENTER_X_TOP_Y)
            "LEFT", "LEFT_EDGE" -> Triple(b.minX, b.centerY, AnchorAlign.CENTER)
            "RIGHT", "RIGHT_EDGE" -> Triple(b.maxX, b.centerY, AnchorAlign.CENTER)
            "LEFT_SIDE", "LEFT_WING", "LEFT_HANDLE" -> Triple(b.minX, b.centerY, AnchorAlign.RIGHT_X_CENTER_Y)
            "RIGHT_SIDE", "RIGHT_WING", "RIGHT_HANDLE" -> Triple(b.maxX, b.centerY, AnchorAlign.LEFT_X_CENTER_Y)
            "TOP_LEFT", "FRONT_LEFT" -> Triple(b.minX + w * 0.12f, b.minY + h * 0.12f, AnchorAlign.CENTER)
            "TOP_RIGHT", "FRONT_RIGHT" -> Triple(b.maxX - w * 0.12f, b.minY + h * 0.12f, AnchorAlign.CENTER)
            "BOTTOM_LEFT", "WHEEL_LEFT", "REAR_WHEEL" -> Triple(b.minX + w * 0.22f, b.maxY, AnchorAlign.CENTER)
            "BOTTOM_RIGHT", "WHEEL_RIGHT", "FRONT_WHEEL" -> Triple(b.maxX - w * 0.22f, b.maxY, AnchorAlign.CENTER)
            "ON_SURFACE", "GROUND", "REST_ON" -> Triple(b.centerX, b.minY, AnchorAlign.CENTER_X_BOTTOM_Y)
            "DOOR", "ENTRANCE" -> Triple(b.centerX, b.maxY, AnchorAlign.CENTER_X_BOTTOM_Y)
            "LEFT_WINDOW", "HEADLIGHT_LEFT" -> Triple(b.minX + w * 0.24f, b.minY + h * 0.45f, AnchorAlign.CENTER)
            "RIGHT_WINDOW", "HEADLIGHT_RIGHT" -> Triple(b.maxX - w * 0.24f, b.minY + h * 0.45f, AnchorAlign.CENTER)
            // Character / anatomy landmark aliases
            "CROWN", "HAIR_TOP" -> Triple(b.centerX, b.minY + h * 0.12f, AnchorAlign.CENTER)
            "FOREHEAD", "BANGS" -> Triple(b.centerX, b.minY + h * 0.28f, AnchorAlign.CENTER)
            "BROW_LINE", "BROWS" -> Triple(b.centerX, b.minY + h * 0.38f, AnchorAlign.CENTER)
            "LEFT_EYE", "EYE_LEFT" -> Triple(b.centerX - w * 0.23f, b.minY + h * 0.49f, AnchorAlign.CENTER)
            "RIGHT_EYE", "EYE_RIGHT" -> Triple(b.centerX + w * 0.23f, b.minY + h * 0.49f, AnchorAlign.CENTER)
            "LEFT_BROW" -> Triple(b.centerX - w * 0.23f, b.minY + h * 0.36f, AnchorAlign.CENTER)
            "RIGHT_BROW" -> Triple(b.centerX + w * 0.23f, b.minY + h * 0.36f, AnchorAlign.CENTER)
            "LEFT_EAR" -> Triple(b.minX, b.minY + h * 0.50f, AnchorAlign.CENTER)
            "RIGHT_EAR" -> Triple(b.maxX, b.minY + h * 0.50f, AnchorAlign.CENTER)
            "NOSE" -> Triple(b.centerX, b.minY + h * 0.62f, AnchorAlign.CENTER)
            "MOUTH" -> Triple(b.centerX, b.minY + h * 0.76f, AnchorAlign.CENTER)
            "CHIN", "JAW" -> Triple(b.centerX, b.maxY, AnchorAlign.CENTER_X_BOTTOM_Y)
            "NECK_BASE" -> Triple(b.centerX, b.maxY, AnchorAlign.CENTER_X_TOP_Y)
            "LEFT_SHOULDER" -> Triple(b.minX + w * 0.08f, b.minY + h * 0.14f, AnchorAlign.CENTER)
            "RIGHT_SHOULDER" -> Triple(b.maxX - w * 0.08f, b.minY + h * 0.14f, AnchorAlign.CENTER)
            "LEFT_BLUSH", "LEFT_CHEEK" -> Triple(b.centerX - w * 0.27f, b.minY + h * 0.63f, AnchorAlign.CENTER)
            "RIGHT_BLUSH", "RIGHT_CHEEK" -> Triple(b.centerX + w * 0.27f, b.minY + h * 0.63f, AnchorAlign.CENTER)
            "CENTER", "INSIDE", "TORSO_CENTER" -> Triple(b.centerX, b.centerY, AnchorAlign.CENTER)
            else -> Triple(b.centerX, b.centerY, AnchorAlign.CENTER)
        }
        return AnchorTarget(
            x = (bx + offsetXNorm * w).coerceIn(0f, 1f),
            y = (by + offsetYNorm * h).coerceIn(0f, 1f),
            align = align,
            parentAxisX = b.centerX,
        )
    }

    enum class AnchorAlign {
        CENTER,
        CENTER_X_BOTTOM_Y,
        CENTER_X_TOP_Y,
        LEFT_X_CENTER_Y,
        RIGHT_X_CENTER_Y,
    }

    data class AnchorTarget(
        val x: Float,
        val y: Float,
        val align: AnchorAlign,
        val parentAxisX: Float,
    )

    /**
     * If [spec] specifies `attachTo` (and optionally `anchor`), resolves the exact anchor point
     * so specs with NO explicit points are auto-positioned on the landmark.
     */
    fun applyAnchorToSpecIfPointless(
        spec: ArtistElementSpec,
        landmarks: List<LandmarkEntry>,
    ): Pair<ArtistElementSpec, Float?> {
        val parent = findLandmark(spec.attachTo, landmarks) ?: return spec to null
        val target = resolveAnchorPoint(spec.anchor, parent.bounds, spec.anchorOffsetX, spec.anchorOffsetY)
        if (spec.points.isNotEmpty() || spec.regionCells.isNotEmpty()) {
            return spec to target.parentAxisX
        }
        val next = spec.copy(
            centerX = spec.centerX ?: target.x,
            centerY = spec.centerY ?: target.y,
        )
        return next to target.parentAxisX
    }

    /**
     * Translates an already-converted [StrokeElement] so it attaches precisely to `attachTo`/`anchor`
     * AND/OR snaps flush onto the nearest supporting surface when `snapToSurface=true`.
     */
    fun applyAttachmentAndSnap(
        element: StrokeElement,
        spec: ArtistElementSpec,
        landmarks: List<LandmarkEntry>,
    ): Pair<StrokeElement, Float?> {
        var cur = element
        var mirrorAxisX: Float? = null

        val hasExplicitPoints = spec.points.isNotEmpty()
        if (spec.attachTo.isNotBlank()) {
            val parent = findLandmark(spec.attachTo, landmarks)
            if (parent != null) {
                mirrorAxisX = parent.centerX
                val target = resolveAnchorPoint(spec.anchor, parent.bounds, spec.anchorOffsetX, spec.anchorOffsetY)
                // Only translate elements that already had points (pointless specs were centered during creation).
                // For point-based specs, translate the element's alignment pivot onto the resolved landmark!
                val b = elementBounds(cur)
                if (hasExplicitPoints && b != null) {
                    val dx = when (target.align) {
                        AnchorAlign.LEFT_X_CENTER_Y -> target.x - b.minX
                        AnchorAlign.RIGHT_X_CENTER_Y -> target.x - b.maxX
                        else -> target.x - b.centerX
                    }
                    val dy = when (target.align) {
                        AnchorAlign.CENTER_X_BOTTOM_Y -> target.y - b.maxY
                        AnchorAlign.CENTER_X_TOP_Y -> target.y - b.minY
                        else -> target.y - b.centerY
                    }
                    cur = translateElement(cur, dx, dy)
                }
            }
        }

        if (spec.snapToSurface || spec.anchor.equals("ON_SURFACE", true) || spec.anchor.equals("GROUND", true)) {
            val b = elementBounds(cur)
            if (b != null) {
                val surfaceY = findNearestSurfaceY(b, landmarks, excludeKey = spec.label.ifBlank { spec.partId })
                if (surfaceY != null) {
                    val dy = surfaceY - b.maxY
                    if (abs(dy) > 0.001f) {
                        cur = translateElement(cur, 0f, dy)
                    }
                }
            }
        }
        return cur to mirrorAxisX
    }

    /**
     * Generates a mathematically exact horizontally mirrored twin of [element] across [axisX],
     * swapping `left` ↔ `right` (and `_l` ↔ `_r`) inside `label`/`partId` cleanly.
     */
    fun buildMirroredTwin(
        element: StrokeElement,
        axisX: Float = 0.50f,
    ): StrokeElement? {
        if (element.points.isEmpty()) return null
        val b = elementBounds(element) ?: return null
        // Skip duplicating if the element already straddles the centerline symmetrically.
        if (abs(b.centerX - axisX) < 0.015f && b.minX < axisX - 0.01f && b.maxX > axisX + 0.01f) {
            return null
        }
        val mirroredPts = element.points.map { p ->
            val mx = (2f * axisX - p.x).coerceIn(0f, 1f)
            // Mirror cubic Bézier handles horizontally and swap in/out tangents for identical curvature!
            val newInX = p.outHandleX?.let { (2f * axisX - it).coerceIn(-0.5f, 1.5f) }
            val newInY = p.outHandleY
            val newOutX = p.inHandleX?.let { (2f * axisX - it).coerceIn(-0.5f, 1.5f) }
            val newOutY = p.inHandleY
            p.copy(
                x = mx,
                inHandleX = newInX,
                inHandleY = newInY,
                outHandleX = newOutX,
                outHandleY = newOutY,
            )
        }
        val mirroredLabel = element.label?.let { swapSideToken(it) }
        val mirroredPartId = element.partId?.let { swapSideToken(it) }
        return element.copy(
            id = java.util.UUID.randomUUID().toString(),
            points = mirroredPts,
            label = mirroredLabel,
            partId = mirroredPartId,
            textRotationDeg = -element.textRotationDeg,
        )
    }

    fun swapSideToken(name: String): String {
        val pairs = listOf(
            "left_" to "right_",
            "right_" to "left_",
            "_left" to "_right",
            "_right" to "_left",
            "_l_" to "_r_",
            "_r_" to "_l_",
            "left" to "right",
            "right" to "left",
        )
        val low = name.lowercase(Locale.US)
        for ((from, to) in pairs) {
            val idx = low.indexOf(from)
            if (idx >= 0) {
                return name.substring(0, idx) + to + name.substring(idx + from.length)
            }
        }
        if (low.endsWith("_l")) return name.dropLast(2) + "_r"
        if (low.endsWith("_r")) return name.dropLast(2) + "_l"
        return "${name}_mirror"
    }

    fun translateElement(el: StrokeElement, dx: Float, dy: Float): StrokeElement {
        if (abs(dx) < 1e-5f && abs(dy) < 1e-5f) return el
        val shifted = el.points.map { p ->
            p.copy(
                x = (p.x + dx).coerceIn(0f, 1f),
                y = (p.y + dy).coerceIn(0f, 1f),
                inHandleX = p.inHandleX?.let { it + dx },
                inHandleY = p.inHandleY?.let { it + dy },
                outHandleX = p.outHandleX?.let { it + dx },
                outHandleY = p.outHandleY?.let { it + dy },
            )
        }
        return el.copy(points = shifted)
    }

    fun elementBounds(el: StrokeElement): NormalizedBounds? {
        if (el.points.isEmpty()) return null
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        el.points.forEach { p ->
            if (!p.x.isFinite() || !p.y.isFinite()) return@forEach
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
        }
        return if (minX.isFinite() && maxX.isFinite()) NormalizedBounds(minX, minY, maxX, maxY) else null
    }

    private fun unionBounds(list: List<NormalizedBounds>): NormalizedBounds {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        list.forEach { b ->
            minX = min(minX, b.minX)
            minY = min(minY, b.minY)
            maxX = max(maxX, b.maxX)
            maxY = max(maxY, b.maxY)
        }
        return NormalizedBounds(minX, minY, maxX, maxY)
    }

    private fun isSurfaceToken(text: String): Boolean {
        val low = text.lowercase(Locale.US)
        return SURFACE_LAYER_TOKENS.any { it in low }
    }

    private fun isSurfaceLabel(text: String): Boolean {
        val low = text.lowercase(Locale.US)
        return SURFACE_LABEL_TOKENS.any { it in low }
    }

    private fun fmt(v: Float): String = String.format(Locale.US, "%.2f", v)
}
