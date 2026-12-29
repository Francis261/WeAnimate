package com.example.engine

import com.example.data.model.NormalizedPoint
import com.example.data.model.StrokeElement
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Non-destructive control-point and path editing engine (M2 / Phase A3).
 * Every edit preserves brushStyle, color, opacity, fill, gradient, taper, blur,
 * trackerTagId, and semantic correspondence metadata.
 */
object PathEditEngine {

    /**
     * Inserts a new control point on the segment between [insertAfterIndex] and [insertAfterIndex]+1,
     * linearly interpolating position and pressure at [t] (default 0.5 midpoint).
     */
    fun insertPoint(
        element: StrokeElement,
        insertAfterIndex: Int,
        t: Float = 0.5f,
    ): StrokeElement {
        val pts = element.points
        if (pts.isEmpty()) return element
        if (pts.size == 1) {
            val p = pts.first()
            return element.copy(points = listOf(p, NormalizedPoint((p.x + 0.01f).coerceIn(0f, 1f), p.y, p.pressure)))
        }
        val idx = insertAfterIndex.coerceIn(0, pts.lastIndex - 1)
        val a = pts[idx]
        val b = pts[idx + 1]
        val f = t.coerceIn(0.05f, 0.95f)
        val inserted = NormalizedPoint(
            x = (a.x + (b.x - a.x) * f).coerceIn(0f, 1f),
            y = (a.y + (b.y - a.y) * f).coerceIn(0f, 1f),
            pressure = (a.pressure + (b.pressure - a.pressure) * f).coerceIn(0.05f, 2f),
            pointId = if (pts.any { it.pointId.isNotBlank() }) "pt_${java.util.UUID.randomUUID().toString().take(8)}" else "",
        )
        val out = pts.toMutableList()
        out.add(idx + 1, inserted)
        return element.copy(points = out)
    }

    /**
     * Moves a single control point by exact target coordinates while preserving pressure, pointId & style.
     */
    fun movePoint(
        element: StrokeElement,
        pointIndex: Int,
        newX: Float,
        newY: Float,
        newPressure: Float? = null,
    ): StrokeElement {
        if (pointIndex !in element.points.indices || !newX.isFinite() || !newY.isFinite()) return element
        val out = element.points.toMutableList()
        val old = out[pointIndex]
        val clampedX = newX.coerceIn(0f, 1f)
        val clampedY = newY.coerceIn(0f, 1f)
        val dx = clampedX - old.x
        val dy = clampedY - old.y
        val p = if (newPressure != null && newPressure.isFinite()) newPressure.coerceIn(0.05f, 2f) else old.pressure
        out[pointIndex] = old.copy(
            x = clampedX,
            y = clampedY,
            pressure = p,
            inHandleX = old.inHandleX?.let { (it + dx).coerceIn(-0.5f, 1.5f) },
            inHandleY = old.inHandleY?.let { (it + dy).coerceIn(-0.5f, 1.5f) },
            outHandleX = old.outHandleX?.let { (it + dx).coerceIn(-0.5f, 1.5f) },
            outHandleY = old.outHandleY?.let { (it + dy).coerceIn(-0.5f, 1.5f) },
        )
        return element.copy(points = out)
    }

    /** Adjusts the incoming and/or outgoing cubic Bézier control handles for a point. */
    fun setHandles(
        element: StrokeElement,
        pointIndex: Int,
        inHandleX: Float? = null,
        inHandleY: Float? = null,
        outHandleX: Float? = null,
        outHandleY: Float? = null,
    ): StrokeElement {
        if (pointIndex !in element.points.indices) return element
        val out = element.points.toMutableList()
        val old = out[pointIndex]
        out[pointIndex] = old.copy(
            inHandleX = inHandleX?.takeIf { it.isFinite() } ?: old.inHandleX,
            inHandleY = inHandleY?.takeIf { it.isFinite() } ?: old.inHandleY,
            outHandleX = outHandleX?.takeIf { it.isFinite() } ?: old.outHandleX,
            outHandleY = outHandleY?.takeIf { it.isFinite() } ?: old.outHandleY,
        )
        return element.copy(points = out)
    }

    /**
     * Deletes a control point while keeping the path valid (minimum 2 points for strokes).
     */
    fun deletePoint(element: StrokeElement, pointIndex: Int): StrokeElement {
        if (element.points.size <= 2 || pointIndex !in element.points.indices) return element
        val out = element.points.toMutableList().apply { removeAt(pointIndex) }
        return element.copy(points = out)
    }

    /**
     * Smooths interior control points using weighted Laplacian smoothing while preserving endpoints
     * and stroke pressure/style.
     */
    fun smoothPoints(
        element: StrokeElement,
        passes: Int = 1,
        strength: Float = 0.5f,
    ): StrokeElement {
        if (element.points.size < 3 || passes <= 0) return element
        val s = strength.coerceIn(0.05f, 1f)
        var cur = element.points
        repeat(passes.coerceIn(1, 6)) {
            val next = ArrayList<NormalizedPoint>(cur.size)
            next.add(cur.first())
            for (i in 1 until cur.lastIndex) {
                val prev = cur[i - 1]
                val p = cur[i]
                val after = cur[i + 1]
                val avgX = (prev.x + after.x) * 0.5f
                val avgY = (prev.y + after.y) * 0.5f
                val nx = (p.x + (avgX - p.x) * s).coerceIn(0f, 1f)
                val ny = (p.y + (avgY - p.y) * s).coerceIn(0f, 1f)
                val dx = nx - p.x
                val dy = ny - p.y
                next.add(
                    p.copy(
                        x = nx,
                        y = ny,
                        inHandleX = p.inHandleX?.let { it + dx },
                        inHandleY = p.inHandleY?.let { it + dy },
                        outHandleX = p.outHandleX?.let { it + dx },
                        outHandleY = p.outHandleY?.let { it + dy },
                    )
                )
            }
            next.add(cur.last())
            cur = next
        }
        return element.copy(points = cur)
    }

    /**
     * Simplifies noisy points with Ramer-Douglas-Peucker while preserving endpoints,
     * pressure at retained points, and all element metadata.
     */
    fun simplifyPoints(element: StrokeElement, tolerance: Float = 0.004f): StrokeElement {
        val pts = element.points
        if (pts.size <= 2 || !tolerance.isFinite() || tolerance <= 0f) return element
        val keep = BooleanArray(pts.size)
        keep[0] = true
        keep[pts.lastIndex] = true
        rdp(pts, 0, pts.lastIndex, tolerance, keep)
        val out = pts.filterIndexed { idx, _ -> keep[idx] }
        return if (out.size >= 2) element.copy(points = out) else element
    }

    /**
     * Adjusts a subset of control points (e.g. "lower-right contour of the beard") using
     * translate, scale around the segment centroid, and rotation without touching other points.
     */
    fun transformSegment(
        element: StrokeElement,
        startIndex: Int,
        endIndex: Int,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        scaleX: Float = 1f,
        scaleY: Float = 1f,
        rotationDeg: Float = 0f,
    ): StrokeElement {
        val pts = element.points
        if (pts.isEmpty()) return element
        val s = startIndex.coerceIn(0, pts.lastIndex)
        val e = endIndex.coerceIn(s, pts.lastIndex)
        val slice = pts.subList(s, e + 1)
        val cx = slice.map { it.x }.average().toFloat()
        val cy = slice.map { it.y }.average().toFloat()
        val rad = Math.toRadians(rotationDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        val sx = scaleX.takeIf { it.isFinite() }?.coerceIn(0.1f, 5f) ?: 1f
        val sy = scaleY.takeIf { it.isFinite() }?.coerceIn(0.1f, 5f) ?: 1f
        val ox = offsetX.takeIf { it.isFinite() } ?: 0f
        val oy = offsetY.takeIf { it.isFinite() } ?: 0f

        val out = pts.mapIndexed { idx, p ->
            if (idx !in s..e) p
            else p.mapCoordinates { px, py ->
                val dx = (px - cx) * sx
                val dy = (py - cy) * sy
                (dx * cosA - dy * sinA + cx + ox).coerceIn(-0.5f, 1.5f) to
                    (dx * sinA + dy * cosA + cy + oy).coerceIn(-0.5f, 1.5f)
            }
        }
        return element.copy(points = out)
    }

    /**
     * Applies a smooth pressure/taper profile across all points while preserving geometry & style.
     */
    fun applyTaperProfile(
        element: StrokeElement,
        startPressure: Float = 0.25f,
        peakPressure: Float = 1.0f,
        endPressure: Float = 0.25f,
    ): StrokeElement {
        val pts = element.points
        if (pts.size < 2) return element
        val sP = startPressure.coerceIn(0.05f, 2f)
        val mP = peakPressure.coerceIn(0.05f, 2f)
        val eP = endPressure.coerceIn(0.05f, 2f)
        val out = pts.mapIndexed { idx, p ->
            val t = idx.toFloat() / pts.lastIndex.toFloat()
            val pressure = if (t <= 0.5f) {
                sP + (mP - sP) * (t * 2f)
            } else {
                mP + (eP - mP) * ((t - 0.5f) * 2f)
            }
            p.copy(pressure = pressure)
        }
        return element.copy(points = out, tapered = true)
    }

    /**
     * Splits a stroke into two valid native paths at [splitIndex], preserving all style & metadata.
     */
    fun splitPath(element: StrokeElement, splitIndex: Int): Pair<StrokeElement, StrokeElement>? {
        val pts = element.points
        if (pts.size < 3) return null
        val idx = splitIndex.coerceIn(1, pts.lastIndex - 1)
        val first = element.copy(points = pts.subList(0, idx + 1).toList())
        val second = element.copy(
            id = java.util.UUID.randomUUID().toString(),
            points = pts.subList(idx, pts.size).toList(),
        )
        return first to second
    }

    /**
     * Joins two compatible paths head-to-tail, preserving [first]'s style and identity.
     */
    fun joinPaths(first: StrokeElement, second: StrokeElement, dedupTolerance: Float = 0.002f): StrokeElement {
        if (first.points.isEmpty()) return first.copy(points = second.points)
        if (second.points.isEmpty()) return first
        val tail = first.points.last()
        val head = second.points.first()
        val skipFirst = hypot((tail.x - head.x).toDouble(), (tail.y - head.y).toDouble()) < dedupTolerance
        val merged = if (skipFirst) {
            first.points + second.points.drop(1)
        } else {
            first.points + second.points
        }
        return first.copy(points = merged)
    }

    private fun rdp(pts: List<NormalizedPoint>, start: Int, end: Int, tol: Float, keep: BooleanArray) {
        if (end - start <= 1) return
        val a = pts[start]
        val b = pts[end]
        var maxDist = -1f
        var maxIdx = -1
        for (i in start + 1 until end) {
            val d = pointToSegmentDist(pts[i], a, b)
            if (d > maxDist) {
                maxDist = d
                maxIdx = i
            }
        }
        if (maxDist > tol && maxIdx > start) {
            keep[maxIdx] = true
            rdp(pts, start, maxIdx, tol, keep)
            rdp(pts, maxIdx, end, tol, keep)
        }
    }

    private fun pointToSegmentDist(p: NormalizedPoint, a: NormalizedPoint, b: NormalizedPoint): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-9f) return hypot((p.x - a.x).toDouble(), (p.y - a.y).toDouble()).toFloat()
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = a.x + dx * t
        val projY = a.y + dy * t
        return hypot((p.x - projX).toDouble(), (p.y - projY).toDouble()).toFloat()
    }

    /**
     * Result of a revision-checked or ID-addressed path edit (P2.1).
     */
    data class PathEditResult(
        val element: StrokeElement,
        val applied: Boolean,
        val error: String? = null,
    )

    /** Ensures every control point on [element] carries a unique stable [NormalizedPoint.pointId]. */
    fun assignStablePointIds(element: StrokeElement): StrokeElement {
        if (element.points.all { it.pointId.isNotBlank() }) return element
        val updated = element.points.mapIndexed { idx, p ->
            if (p.pointId.isNotBlank()) p
            else p.copy(pointId = "pt_${element.id.take(6)}_$idx")
        }
        return element.copy(points = updated)
    }

    /** Deterministic content revision hash used to reject stale index-based point edits. */
    fun computePathRevision(element: StrokeElement): String {
        val sb = StringBuilder()
        sb.append(element.id).append(':').append(element.points.size).append(':')
        element.points.forEach { p ->
            sb.append(p.pointId).append('@')
                .append((p.x * 1000).toInt()).append(',')
                .append((p.y * 1000).toInt()).append(';')
        }
        return Integer.toHexString(sb.toString().hashCode())
    }

    /** Moves the control point identified by stable [pointId], rejecting stale/unknown IDs. */
    fun movePointById(
        element: StrokeElement,
        pointId: String,
        newX: Float,
        newY: Float,
        newPressure: Float? = null,
    ): PathEditResult {
        if (pointId.isBlank()) return PathEditResult(element, false, "Missing stable pointId.")
        val idx = element.points.indexOfFirst { it.pointId == pointId }
        if (idx < 0) return PathEditResult(element, false, "Stale point reference: pointId \"$pointId\" not found.")
        return PathEditResult(movePoint(element, idx, newX, newY, newPressure), true)
    }

    /** Deletes the control point identified by stable [pointId], rejecting stale IDs. */
    fun deletePointById(element: StrokeElement, pointId: String): PathEditResult {
        if (pointId.isBlank()) return PathEditResult(element, false, "Missing stable pointId.")
        val idx = element.points.indexOfFirst { it.pointId == pointId }
        if (idx < 0) return PathEditResult(element, false, "Stale point reference: pointId \"$pointId\" not found.")
        if (element.points.size <= 2) return PathEditResult(element, false, "Cannot delete below 2 control points.")
        return PathEditResult(deletePoint(element, idx), true)
    }

    /** Inserts a midpoint after the control point identified by stable [pointId]. */
    fun insertPointAfterId(element: StrokeElement, pointId: String, t: Float = 0.5f): PathEditResult {
        if (pointId.isBlank()) return PathEditResult(element, false, "Missing stable pointId.")
        val idx = element.points.indexOfFirst { it.pointId == pointId }
        if (idx < 0) return PathEditResult(element, false, "Stale point reference: pointId \"$pointId\" not found.")
        return PathEditResult(insertPoint(element, idx, t), true)
    }

    /**
     * Guards an index-based edit against concurrent insertions/deletions/reorders by requiring
     * either a matching [pointId] or a matching [expectedRevision].
     */
    fun movePointChecked(
        element: StrokeElement,
        pointIndex: Int,
        newX: Float,
        newY: Float,
        pointId: String? = null,
        expectedRevision: String? = null,
    ): PathEditResult {
        if (!pointId.isNullOrBlank()) return movePointById(element, pointId, newX, newY)
        if (!expectedRevision.isNullOrBlank() && computePathRevision(element) != expectedRevision) {
            return PathEditResult(element, false, "Stale path revision: reload element points before editing index $pointIndex.")
        }
        if (pointIndex !in element.points.indices) {
            return PathEditResult(element, false, "Point index $pointIndex out of bounds (0..${element.points.lastIndex}).")
        }
        return PathEditResult(movePoint(element, pointIndex, newX, newY), true)
    }
}
