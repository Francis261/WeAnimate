package com.example.engine

import com.example.data.model.FrameData
import com.example.data.model.LayerTransform
import com.example.data.model.NormalizedPoint
import com.example.data.model.StrokeElement
import com.example.data.model.TweenEasing
import java.util.UUID
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class MatchMethod {
    EXACT_ID,
    SEMANTIC_PART,
    CORRESPONDENCE_GROUP,
    GEOMETRIC_STYLE,
}

data class ElementMatchPair(
    val startElement: StrokeElement,
    val endElement: StrokeElement,
    val method: MatchMethod,
    val confidence: Float,
)

data class AmbiguousMatch(
    val startElementId: String,
    val candidateEndIds: List<String>,
    val reason: String,
)

data class CorrespondenceReport(
    val matches: List<ElementMatchPair>,
    val addedInEnd: List<StrokeElement>,
    val removedFromStart: List<StrokeElement>,
    val ambiguous: List<AmbiguousMatch>,
)

data class TweenGenerationResult(
    val frames: List<FrameData>,
    val correspondence: CorrespondenceReport,
)

/**
 * Generates smooth intermediate animation frames (in-betweens) between two keyframes
 * using semantic element correspondence, arc-length path resampling, shortest-angle
 * rotation wrapping, and eased interpolation.
 */
object TweenEngine {

    /**
     * Backward-compatible entry point used by existing editor/AI callers.
     */
    fun generateInBetweens(
        startFrame: FrameData,
        endFrame: FrameData,
        inBetweenCount: Int,
        easing: TweenEasing,
    ): List<FrameData> = generateInBetweensDetailed(
        startFrame = startFrame,
        endFrame = endFrame,
        inBetweenCount = inBetweenCount,
        easing = easing,
    ).frames

    /**
     * Detailed tween generator returning both interpolated frames and the semantic
     * [CorrespondenceReport] (including unmatched/added/removed/ambiguous elements).
     */
    fun generateInBetweensDetailed(
        startFrame: FrameData,
        endFrame: FrameData,
        inBetweenCount: Int,
        easing: TweenEasing,
        holdFrame: Boolean = false,
    ): TweenGenerationResult {
        val count = inBetweenCount.coerceIn(1, 12)
        val report = computeCorrespondence(startFrame.elements, endFrame.elements)
        val result = mutableListOf<FrameData>()

        for (step in 1..count) {
            val rawT = step.toFloat() / (count + 1).toFloat()
            val t = if (holdFrame) 0f else applyEasing(rawT, easing)

            val transform = LayerTransform(
                offsetX = lerp(startFrame.transform.offsetX, endFrame.transform.offsetX, t),
                offsetY = lerp(startFrame.transform.offsetY, endFrame.transform.offsetY, t),
                scale = lerp(startFrame.transform.scale, endFrame.transform.scale, t),
                rotationDeg = lerpAngleShortestDeg(startFrame.transform.rotationDeg, endFrame.transform.rotationDeg, t),
                scaleX = lerp(startFrame.transform.scaleX, endFrame.transform.scaleX, t),
                scaleY = lerp(startFrame.transform.scaleY, endFrame.transform.scaleY, t),
            )

            val elements = if (holdFrame) {
                startFrame.elements.map { it.copy(id = UUID.randomUUID().toString()) }
            } else {
                buildList {
                    for (pair in report.matches) {
                        add(interpolateElement(pair.startElement, pair.endElement, t))
                    }
                    // Fade out removed parts gently rather than snapping/vanishing immediately
                    for (removed in report.removedFromStart) {
                        val fade = (1f - t).coerceIn(0f, 1f)
                        if (fade > 0.04f) {
                            add(removed.copy(id = UUID.randomUUID().toString(), opacity = removed.opacity * fade))
                        }
                    }
                    // Fade in newly introduced parts smoothly across the transition
                    for (added in report.addedInEnd) {
                        val fade = t.coerceIn(0f, 1f)
                        if (fade > 0.04f) {
                            add(added.copy(id = UUID.randomUUID().toString(), opacity = added.opacity * fade))
                        }
                    }
                }
            }

            result.add(
                FrameData(
                    id = UUID.randomUUID().toString(),
                    elements = elements,
                    transform = transform,
                    backgroundImagePath = startFrame.backgroundImagePath,
                    holdCount = 1,
                )
            )
        }
        return TweenGenerationResult(frames = result, correspondence = report)
    }

    /**
     * Resolves correspondence between two element lists using strict identity precedence:
     * 1. Exact [StrokeElement.id] match (when IDs are non-blank and unique)
     * 2. Semantic identity (`characterId` + `partId`)
     * 3. Correspondence group (`correspondenceGroupId`) when unique within each frame
     * 4. Constrained geometric/style similarity — surfacing ambiguous candidates explicitly
     *    instead of guessing silently by list index.
     */
    fun computeCorrespondence(
        startElements: List<StrokeElement>,
        endElements: List<StrokeElement>,
    ): CorrespondenceReport {
        val usedStart = mutableSetOf<Int>()
        val usedEnd = mutableSetOf<Int>()
        val matches = mutableListOf<ElementMatchPair>()
        val ambiguous = mutableListOf<AmbiguousMatch>()

        // Pass 1: Exact ID
        val endById = endElements.withIndex().associateBy { it.value.id }
        for ((si, s) in startElements.withIndex()) {
            if (s.id.isBlank()) continue
            val match = endById[s.id] ?: continue
            if (match.index in usedEnd) continue
            usedStart.add(si)
            usedEnd.add(match.index)
            matches.add(ElementMatchPair(s, match.value, MatchMethod.EXACT_ID, 1.0f))
        }

        // Pass 2: Semantic (characterId, partId)
        for ((si, s) in startElements.withIndex()) {
            if (si in usedStart || s.partId.isNullOrBlank()) continue
            val candidates = endElements.withIndex().filter { (ei, e) ->
                ei !in usedEnd &&
                    !e.partId.isNullOrBlank() &&
                    e.partId.equals(s.partId, ignoreCase = true) &&
                    (s.characterId.orEmpty()).equals(e.characterId.orEmpty(), ignoreCase = true)
            }
            if (candidates.size == 1) {
                val c = candidates.first()
                usedStart.add(si)
                usedEnd.add(c.index)
                matches.add(ElementMatchPair(s, c.value, MatchMethod.SEMANTIC_PART, 0.96f))
            } else if (candidates.size > 1) {
                ambiguous.add(
                    AmbiguousMatch(
                        startElementId = s.id,
                        candidateEndIds = candidates.map { it.value.id },
                        reason = "Multiple end elements share partId=\"${s.partId}\"",
                    )
                )
            }
        }

        // Pass 3: Correspondence group (unique 1-to-1)
        for ((si, s) in startElements.withIndex()) {
            if (si in usedStart || s.correspondenceGroupId.isNullOrBlank()) continue
            val candidates = endElements.withIndex().filter { (ei, e) ->
                ei !in usedEnd &&
                    !e.correspondenceGroupId.isNullOrBlank() &&
                    e.correspondenceGroupId.equals(s.correspondenceGroupId, ignoreCase = true)
            }
            if (candidates.size == 1) {
                val c = candidates.first()
                usedStart.add(si)
                usedEnd.add(c.index)
                matches.add(ElementMatchPair(s, c.value, MatchMethod.CORRESPONDENCE_GROUP, 0.88f))
            } else if (candidates.size > 1) {
                ambiguous.add(
                    AmbiguousMatch(
                        startElementId = s.id,
                        candidateEndIds = candidates.map { it.value.id },
                        reason = "Multiple end elements share correspondenceGroupId=\"${s.correspondenceGroupId}\"",
                    )
                )
            }
        }

        // Pass 4: Constrained geometric + style similarity (never guesses blindly on ambiguous ties!)
        val flaggedStartIds = ambiguous.map { it.startElementId }.toSet()
        for ((si, s) in startElements.withIndex()) {
            if (si in usedStart || s.id in flaggedStartIds) continue
            // Never geometrically pair elements that explicitly declare different semantic partIds!
            val scored = endElements.withIndex().mapNotNull { (ei, e) ->
                if (ei in usedEnd) return@mapNotNull null
                if (!s.partId.isNullOrBlank() && !e.partId.isNullOrBlank() && !s.partId.equals(e.partId, ignoreCase = true)) {
                    return@mapNotNull null
                }
                if (s.shapeKind != e.shapeKind || s.isEraser != e.isEraser) return@mapNotNull null
                if ((s.textContent != null) != (e.textContent != null)) return@mapNotNull null
                val score = similarityScore(s, e)
                if (score >= 0.58f) ei to score else null
            }.sortedByDescending { it.second }

            if (scored.isEmpty()) continue
            val best = scored.first()
            val second = scored.getOrNull(1)
            if (second != null && (best.second - second.second) < 0.08f) {
                ambiguous.add(
                    AmbiguousMatch(
                        startElementId = s.id,
                        candidateEndIds = scored.take(3).map { endElements[it.first].id },
                        reason = "Ambiguous geometric/style similarity (${"%.2f".format(best.second)} vs ${"%.2f".format(second.second)})",
                    )
                )
                continue
            }
            usedStart.add(si)
            usedEnd.add(best.first)
            matches.add(ElementMatchPair(s, endElements[best.first], MatchMethod.GEOMETRIC_STYLE, best.second))
        }

        // Narrow safe case: when both frames contain exactly ONE element with compatible shape/style
        // and no conflicting explicit partIds (e.g. a ball moving across the whole canvas).
        if (matches.isEmpty() && ambiguous.isEmpty() && startElements.size == 1 && endElements.size == 1) {
            val s = startElements[0]
            val e = endElements[0]
            val partConflict = !s.partId.isNullOrBlank() && !e.partId.isNullOrBlank() &&
                !s.partId.equals(e.partId, ignoreCase = true)
            if (!partConflict && s.shapeKind == e.shapeKind && s.isEraser == e.isEraser &&
                (s.textContent != null) == (e.textContent != null) && s.brushStyle == e.brushStyle
            ) {
                usedStart.add(0)
                usedEnd.add(0)
                matches.add(ElementMatchPair(s, e, MatchMethod.GEOMETRIC_STYLE, similarityScore(s, e).coerceAtLeast(0.5f)))
            }
        }

        val removed = startElements.filterIndexed { idx, _ -> idx !in usedStart }
        val added = endElements.filterIndexed { idx, _ -> idx !in usedEnd }
        return CorrespondenceReport(
            matches = matches,
            addedInEnd = added,
            removedFromStart = removed,
            ambiguous = ambiguous,
        )
    }

    /**
     * Arc-length resamples a polyline into [targetCount] evenly spaced points, safely handling
     * single-point and zero-length paths without NaN/division-by-zero.
     */
    fun resampleByArcLength(points: List<NormalizedPoint>, targetCount: Int): List<NormalizedPoint> {
        val n = targetCount.coerceAtLeast(1)
        if (points.isEmpty()) return emptyList()
        if (points.size == 1 || n == 1) {
            return List(n) { points.first() }
        }
        val cumLen = FloatArray(points.size)
        for (i in 1 until points.size) {
            val dx = points[i].x - points[i - 1].x
            val dy = points[i].y - points[i - 1].y
            val d = hypot(dx.toDouble(), dy.toDouble()).toFloat()
            cumLen[i] = cumLen[i - 1] + (if (d.isFinite()) d else 0f)
        }
        val total = cumLen.last()
        if (total < 1e-6f) {
            return List(n) { idx ->
                val srcIdx = ((idx.toFloat() / (n - 1).coerceAtLeast(1)) * (points.lastIndex)).toInt().coerceIn(0, points.lastIndex)
                points[srcIdx]
            }
        }
        val out = ArrayList<NormalizedPoint>(n)
        var seg = 0
        for (i in 0 until n) {
            val targetDist = (i.toFloat() / (n - 1).coerceAtLeast(1)) * total
            while (seg < cumLen.lastIndex - 1 && cumLen[seg + 1] < targetDist) seg++
            val segStart = cumLen[seg]
            val segEnd = cumLen[seg + 1]
            val span = segEnd - segStart
            val localT = if (span > 1e-6f) ((targetDist - segStart) / span).coerceIn(0f, 1f) else 0f
            val a = points[seg]
            val b = points[seg + 1]
            out.add(
                NormalizedPoint(
                    x = lerp(a.x, b.x, localT),
                    y = lerp(a.y, b.y, localT),
                    pressure = lerp(a.pressure, b.pressure, localT),
                )
            )
        }
        return out
    }

    /**
     * Shortest-angle 2D degree interpolation (e.g. 359° -> 1° travels +2°, never -358°).
     */
    fun lerpAngleShortestDeg(startDeg: Float, endDeg: Float, t: Float): Float {
        if (!startDeg.isFinite() || !endDeg.isFinite() || !t.isFinite()) return 0f
        var delta = (endDeg - startDeg) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return startDeg + delta * t
    }

    /**
     * Cubic Bézier easing evaluation for custom timing curves (handles overshoot safely).
     */
    fun evaluateCubicBezier(t: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val u = t.coerceIn(0f, 1f)
        if (u <= 0f || u >= 1f) return u
        val cx = 3f * x1
        val bx = 3f * (x2 - x1) - cx
        val ax = 1f - cx - bx
        val cy = 3f * y1
        val by = 3f * (y2 - y1) - cy
        val ay = 1f - cy - by
        var s = u
        repeat(6) {
            val sx = ((ax * s + bx) * s + cx) * s - u
            val dx = (3f * ax * s + 2f * bx) * s + cx
            if (abs(dx) < 1e-5f) return@repeat
            s = (s - sx / dx).coerceIn(0f, 1f)
        }
        return ((ay * s + by) * s + cy) * s
    }

    private fun interpolateElement(a: StrokeElement, b: StrokeElement, t: Float): StrokeElement {
        val interpPoints = when {
            a.points.isEmpty() || b.points.isEmpty() -> a.points
            a.points.size == b.points.size -> {
                a.points.mapIndexed { i, pa ->
                    val pb = b.points[i]
                    NormalizedPoint(
                        x = lerp(pa.x, pb.x, t),
                        y = lerp(pa.y, pb.y, t),
                        pressure = lerp(pa.pressure, pb.pressure, t),
                    )
                }
            }
            else -> {
                val targetLen = max(a.points.size, b.points.size).coerceAtMost(96)
                val ra = resampleByArcLength(a.points, targetLen)
                val rb = resampleByArcLength(b.points, targetLen)
                ra.mapIndexed { i, pa ->
                    val pb = rb[i]
                    NormalizedPoint(
                        x = lerp(pa.x, pb.x, t),
                        y = lerp(pa.y, pb.y, t),
                        pressure = lerp(pa.pressure, pb.pressure, t),
                    )
                }
            }
        }

        return a.copy(
            id = UUID.randomUUID().toString(),
            points = interpPoints,
            colorArgb = lerpColor(a.colorArgb, b.colorArgb, t),
            fillColorArgb = if (a.fillColorArgb != null && b.fillColorArgb != null) {
                lerpColor(a.fillColorArgb, b.fillColorArgb, t)
            } else a.fillColorArgb,
            gradientEndColorArgb = if (a.gradientEndColorArgb != null && b.gradientEndColorArgb != null) {
                lerpColor(a.gradientEndColorArgb, b.gradientEndColorArgb, t)
            } else a.gradientEndColorArgb,
            strokeWidthNorm = lerp(a.strokeWidthNorm, b.strokeWidthNorm, t),
            opacity = lerp(a.opacity, b.opacity, t).coerceIn(0f, 1f),
            textSizeNorm = lerp(a.textSizeNorm, b.textSizeNorm, t),
            textRotationDeg = lerpAngleShortestDeg(a.textRotationDeg, b.textRotationDeg, t),
        )
    }

    private fun similarityScore(a: StrokeElement, b: StrokeElement): Float {
        if (a.points.isEmpty() || b.points.isEmpty()) return 0f
        val ac = centroid(a.points)
        val bc = centroid(b.points)
        val dist = hypot((ac.x - bc.x).toDouble(), (ac.y - bc.y).toDouble()).toFloat()
        val posScore = (1f - dist / 0.45f).coerceIn(0f, 1f)
        val styleScore = if (a.brushStyle == b.brushStyle) 1f else 0.4f
        val colorDist = colorDistanceNorm(a.colorArgb, b.colorArgb)
        val colorScore = (1f - colorDist).coerceIn(0f, 1f)
        val wRatio = min(a.strokeWidthNorm, b.strokeWidthNorm) / max(a.strokeWidthNorm, b.strokeWidthNorm).coerceAtLeast(1e-5f)
        return posScore * 0.45f + styleScore * 0.2f + colorScore * 0.2f + wRatio * 0.15f
    }

    private fun colorDistanceNorm(a: Long, b: Long): Float {
        val ca = a.toInt()
        val cb = b.toInt()
        val dr = abs(((ca shr 16) and 0xFF) - ((cb shr 16) and 0xFF))
        val dg = abs(((ca shr 8) and 0xFF) - ((cb shr 8) and 0xFF))
        val db = abs((ca and 0xFF) - (cb and 0xFF))
        return (dr + dg + db) / (255f * 3f)
    }

    private fun centroid(pts: List<NormalizedPoint>): NormalizedPoint {
        val sx = pts.sumOf { it.x.toDouble() }.toFloat() / pts.size
        val sy = pts.sumOf { it.y.toDouble() }.toFloat() / pts.size
        return NormalizedPoint(sx, sy)
    }

    private fun applyEasing(t: Float, easing: TweenEasing): Float {
        return when (easing) {
            TweenEasing.LINEAR -> t
            TweenEasing.EASE_IN_OUT -> 0.5f - 0.5f * cos(Math.PI * t).toFloat()
            TweenEasing.BOUNCE -> {
                val c1 = 1.70158f
                val c3 = c1 + 1f
                val p = t - 1f
                (1f + c3 * p * p * p + c1 * p * p).coerceIn(0f, 1.12f)
            }
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun lerpColor(a: Long, b: Long, t: Float): Long {
        val clampedT = t.coerceIn(0f, 1f)
        val ca = a.toInt()
        val cb = b.toInt()
        val aa = ((ca shr 24) and 0xFF)
        val ar = ((ca shr 16) and 0xFF)
        val ag = ((ca shr 8) and 0xFF)
        val ab = (ca and 0xFF)
        val ba = ((cb shr 24) and 0xFF)
        val br = ((cb shr 16) and 0xFF)
        val bg = ((cb shr 8) and 0xFF)
        val bb = (cb and 0xFF)
        val oa = (aa + (ba - aa) * clampedT).toInt().coerceIn(0, 255)
        val or = (ar + (br - ar) * clampedT).toInt().coerceIn(0, 255)
        val og = (ag + (bg - ag) * clampedT).toInt().coerceIn(0, 255)
        val ob = (ab + (bb - ab) * clampedT).toInt().coerceIn(0, 255)
        return ((oa.toLong() shl 24) or (or.toLong() shl 16) or (og.toLong() shl 8) or ob.toLong())
    }
}
