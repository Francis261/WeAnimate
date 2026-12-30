package com.example.ai.artist.spatial

import android.graphics.Bitmap
import com.example.data.model.ProjectData
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

data class SpatialIssue(
    val objectId: String,
    val objectName: String,
    val severity: String, // BLOCKER | WARNING
    val kind: String, // MISSING | REGION_MISMATCH | CENTER_OFFSET | SIZE_MISMATCH | OUT_OF_BOUNDS | ACCIDENTAL_COVERAGE | RELATION_MISMATCH
    val message: String,
    val measuredValue: Float = 0f,
    val expectedValue: Float = 0f,
)

/**
 * Minimal targeted fix targeting only the affected object so the AI never redraws the whole scene.
 */
data class SpatialCorrection(
    val objectId: String,
    val objectName: String,
    val layerName: String,
    val dx: Float = 0f,
    val dy: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val actionHint: String,
)

data class SpatialVerificationReport(
    val frameIndex: Int,
    val resolution: SpatialGridResolution,
    val passed: Boolean,
    val score: Int,
    val source: String = "DETERMINISTIC_GEOMETRY",
    val issues: List<SpatialIssue> = emptyList(),
    val corrections: List<SpatialCorrection> = emptyList(),
)

/**
 * Compares live [ProjectData] geometry (derived from actual strokes & shapes) against a
 * [SpatialScenePlan] to detect misplaced, mis-sized, clipped, or overlapping artwork and
 * compute targeted transform corrections.
 */
object SpatialVerifier {

    fun verifyFrame(
        project: ProjectData,
        frameIndex: Int,
        plan: SpatialScenePlan,
        centerTolerance: Float = 0.08f,
        sizeRatioTolerance: Float = 0.35f,
        minRegionIou: Float = 0.35f,
    ): SpatialVerificationReport {
        val spec = SpatialGridEngine.specFor(
            plan.resolution,
            (project.aspectRatio * 1000f).toInt().coerceAtLeast(100),
            1000,
        )
        val index = SpatialOccupancyIndex(spec).apply { rebuildFromProject(project, frameIndex) }
        val actualBoundsMap = index.objectBounds()
        val issues = mutableListOf<SpatialIssue>()
        val corrections = mutableListOf<SpatialCorrection>()

        val actualByPlanId = mutableMapOf<String, SpatialRect>()
        for (obj in plan.objects) {
            val actual = resolveActualBounds(project, frameIndex, obj, actualBoundsMap)
            if (actual == null) {
                issues.add(
                    SpatialIssue(
                        objectId = obj.id,
                        objectName = obj.name,
                        severity = "BLOCKER",
                        kind = "MISSING",
                        message = "Planned object \"${obj.name}\" is missing on F${frameIndex + 1}.",
                    ),
                )
                corrections.add(
                    SpatialCorrection(
                        objectId = obj.id,
                        objectName = obj.name,
                        layerName = obj.layerName,
                        actionHint = "Draw \"${obj.name}\" inside cells [${SpatialGridEngine.formatRegionLabel(spec, obj.regionCells, 6)}].",
                    ),
                )
                continue
            }
            actualByPlanId[obj.id] = actual

            val dx = obj.centerX - actual.centerX
            val dy = obj.centerY - actual.centerY
            val dist = hypot(dx, dy)
            val iou = obj.bounds.iou(actual)
            val sx = if (actual.width > 1e-4f) (obj.width / actual.width).coerceIn(0.25f, 4f) else 1f
            val sy = if (actual.height > 1e-4f) (obj.height / actual.height).coerceIn(0.25f, 4f) else 1f
            var needsTransform = false

            if (actual.isOutOfCanvas()) {
                issues.add(
                    SpatialIssue(
                        objectId = obj.id,
                        objectName = obj.name,
                        severity = "WARNING",
                        kind = "OUT_OF_BOUNDS",
                        message = "\"${obj.name}\" extends outside normalized canvas bounds.",
                    ),
                )
                needsTransform = true
            }

            if (dist > centerTolerance) {
                issues.add(
                    SpatialIssue(
                        objectId = obj.id,
                        objectName = obj.name,
                        severity = if (dist > centerTolerance * 2f) "BLOCKER" else "WARNING",
                        kind = "CENTER_OFFSET",
                        message = String.format(Locale.US, "\"%s\" center is off by %.2f (dx=%.2f, dy=%.2f).", obj.name, dist, dx, dy),
                        measuredValue = dist,
                        expectedValue = centerTolerance,
                    ),
                )
                needsTransform = true
            }

            if (abs(sx - 1f) > sizeRatioTolerance || abs(sy - 1f) > sizeRatioTolerance) {
                issues.add(
                    SpatialIssue(
                        objectId = obj.id,
                        objectName = obj.name,
                        severity = "WARNING",
                        kind = "SIZE_MISMATCH",
                        message = String.format(Locale.US, "\"%s\" size ratio mismatch (scale needed %.2fx%.2f).", obj.name, sx, sy),
                        measuredValue = maxOf(abs(sx - 1f), abs(sy - 1f)),
                        expectedValue = sizeRatioTolerance,
                    ),
                )
                needsTransform = true
            }

            if (iou < minRegionIou) {
                val actualCells = SpatialGridEngine.cellsForBounds(spec, actual)
                issues.add(
                    SpatialIssue(
                        objectId = obj.id,
                        objectName = obj.name,
                        severity = if (iou < 0.15f) "BLOCKER" else "WARNING",
                        kind = "REGION_MISMATCH",
                        message = String.format(
                            Locale.US,
                            "\"%s\" region IoU=%.2f (expected [%s], actual [%s]).",
                            obj.name,
                            iou,
                            SpatialGridEngine.formatRegionLabel(spec, obj.regionCells, 4),
                            SpatialGridEngine.formatRegionLabel(spec, actualCells, 4),
                        ),
                        measuredValue = iou,
                        expectedValue = minRegionIou,
                    ),
                )
                needsTransform = true
            }

            if (needsTransform) {
                corrections.add(
                    SpatialCorrection(
                        objectId = obj.id,
                        objectName = obj.name,
                        layerName = obj.layerName,
                        dx = dx,
                        dy = dy,
                        scaleX = sx,
                        scaleY = sy,
                        actionHint = String.format(
                            Locale.US,
                            "TRANSFORM_ELEMENTS \"%s\" by offset=(%.2f, %.2f), scale=(%.2f, %.2f) instead of redrawing.",
                            obj.name,
                            dx,
                            dy,
                            sx,
                            sy,
                        ),
                    ),
                )
            }
        }

        // Detect accidental coverage of unrelated objects
        val plannedList = plan.objects
        for (i in plannedList.indices) {
            val a = plannedList[i]
            val rectA = actualByPlanId[a.id] ?: continue
            for (j in i + 1 until plannedList.size) {
                val b = plannedList[j]
                val rectB = actualByPlanId[b.id] ?: continue
                val related = a.relationships.any { it.targetObjectId == b.id } || b.relationships.any { it.targetObjectId == a.id }
                if (a.allowOverlap || b.allowOverlap || related) continue
                val inter = rectA.intersectionArea(rectB)
                val minArea = minOf(rectA.area, rectB.area).coerceAtLeast(1e-6f)
                val ratio = inter / minArea
                if (ratio > 0.30f) {
                    issues.add(
                        SpatialIssue(
                            objectId = a.id,
                            objectName = a.name,
                            severity = "WARNING",
                            kind = "ACCIDENTAL_COVERAGE",
                            message = String.format(Locale.US, "\"%s\" accidentally covers %d%% of \"%s\".", a.name, (ratio * 100f).toInt(), b.name),
                            measuredValue = ratio,
                            expectedValue = 0.30f,
                        ),
                    )
                }
            }
        }

        // Check declared spatial relationships against actual rendered positions
        for (obj in plannedList) {
            val actualA = actualByPlanId[obj.id] ?: continue
            for (rel in obj.relationships) {
                val target = plannedList.firstOrNull { it.id == rel.targetObjectId } ?: continue
                val actualB = actualByPlanId[target.id] ?: continue
                val dummyA = obj.copy(bounds = actualA)
                val dummyB = target.copy(bounds = actualB)
                if (!SpatialPlanner.satisfiesRelationship(dummyA, dummyB, rel.kind)) {
                    issues.add(
                        SpatialIssue(
                            objectId = obj.id,
                            objectName = obj.name,
                            severity = "WARNING",
                            kind = "RELATION_MISMATCH",
                            message = "\"${obj.name}\" does not satisfy ${rel.kind.name} \"${target.name}\" in actual geometry.",
                        ),
                    )
                }
            }
        }

        val blockers = issues.count { it.severity == "BLOCKER" }
        val warnings = issues.count { it.severity == "WARNING" }
        val score = (100 - blockers * 25 - warnings * 8).coerceIn(0, 100)
        return SpatialVerificationReport(
            frameIndex = frameIndex,
            resolution = plan.resolution,
            passed = blockers == 0 && score >= 70,
            score = score,
            source = "DETERMINISTIC_GEOMETRY",
            issues = issues,
            corrections = corrections,
        )
    }

    /**
     * Runs deterministic geometry verification AND validates actual rendered pixels inside each
     * planned object region against [backgroundColorArgb] so invisible strokes, clipped rasters,
     * zero-alpha layers, or erased pixels are caught reliably.
     */
    fun verifyFrameWithBitmap(
        project: ProjectData,
        frameIndex: Int,
        plan: SpatialScenePlan,
        renderedBitmap: Bitmap,
        backgroundColorArgb: Long = project.backgroundColorArgb,
        minPixelCoverage: Float = 0.03f,
        centerTolerance: Float = 0.08f,
        sizeRatioTolerance: Float = 0.35f,
        minRegionIou: Float = 0.35f,
    ): SpatialVerificationReport {
        val base = verifyFrame(
            project = project,
            frameIndex = frameIndex,
            plan = plan,
            centerTolerance = centerTolerance,
            sizeRatioTolerance = sizeRatioTolerance,
            minRegionIou = minRegionIou,
        )
        if (renderedBitmap.isRecycled || renderedBitmap.width <= 0 || renderedBitmap.height <= 0) {
            return base
        }

        val w = renderedBitmap.width
        val h = renderedBitmap.height
        val bgColor = backgroundColorArgb.toInt()
        val bgR = android.graphics.Color.red(bgColor)
        val bgG = android.graphics.Color.green(bgColor)
        val bgB = android.graphics.Color.blue(bgColor)
        val extraIssues = mutableListOf<SpatialIssue>()
        val extraCorrections = mutableListOf<SpatialCorrection>()

        for (obj in plan.objects) {
            // Skip checking invisible pixels for objects already flagged missing by geometry
            if (base.issues.any { it.objectId == obj.id && it.kind == "MISSING" }) continue
            val clipped = obj.bounds.clippedToCanvas()
            if (clipped.isEmpty()) continue
            val x0 = (clipped.left * w).toInt().coerceIn(0, w - 1)
            val y0 = (clipped.top * h).toInt().coerceIn(0, h - 1)
            val x1 = (clipped.right * w).toInt().coerceIn(x0 + 1, w)
            val y1 = (clipped.bottom * h).toInt().coerceIn(y0 + 1, h)
            val stepX = ((x1 - x0) / 18).coerceAtLeast(1)
            val stepY = ((y1 - y0) / 18).coerceAtLeast(1)

            var totalSamples = 0
            var foregroundSamples = 0
            var y = y0
            while (y < y1) {
                var x = x0
                while (x < x1) {
                    val px = renderedBitmap.getPixel(x, y)
                    val a = android.graphics.Color.alpha(px)
                    val diff = kotlin.math.abs(android.graphics.Color.red(px) - bgR) +
                        kotlin.math.abs(android.graphics.Color.green(px) - bgG) +
                        kotlin.math.abs(android.graphics.Color.blue(px) - bgB)
                    if (a > 24 && diff > 18) foregroundSamples++
                    totalSamples++
                    x += stepX
                }
                y += stepY
            }
            val pixelCov = if (totalSamples > 0) foregroundSamples.toFloat() / totalSamples.toFloat() else 0f
            if (pixelCov < minPixelCoverage) {
                extraIssues.add(
                    SpatialIssue(
                        objectId = obj.id,
                        objectName = obj.name,
                        severity = "BLOCKER",
                        kind = "INVISIBLE_OR_UNRENDERED",
                        message = String.format(
                            Locale.US,
                            "\"%s\" has only %.1f%% visible foreground pixels inside planned region on F%d.",
                            obj.name,
                            pixelCov * 100f,
                            frameIndex + 1,
                        ),
                        measuredValue = pixelCov,
                        expectedValue = minPixelCoverage,
                    ),
                )
                extraCorrections.add(
                    SpatialCorrection(
                        objectId = obj.id,
                        objectName = obj.name,
                        layerName = obj.layerName,
                        actionHint = "Check visibility, opacity, color contrast, or clipping mask on \"${obj.name}\".",
                    ),
                )
            }
        }

        val allIssues = base.issues + extraIssues
        val allCorrections = base.corrections + extraCorrections
        val blockers = allIssues.count { it.severity == "BLOCKER" }
        val warnings = allIssues.count { it.severity == "WARNING" }
        val score = (100 - blockers * 25 - warnings * 8).coerceIn(0, 100)
        return SpatialVerificationReport(
            frameIndex = frameIndex,
            resolution = plan.resolution,
            passed = blockers == 0 && score >= 70,
            score = score,
            source = "GEOMETRY_AND_BITMAP_PIXELS",
            issues = allIssues,
            corrections = allCorrections,
        )
    }

    private fun resolveActualBounds(
        project: ProjectData,
        frameIndex: Int,
        planObj: SpatialObjectPlan,
        indexBounds: Map<String, SpatialRect>,
    ): SpatialRect? {
        indexBounds[planObj.id]?.let { return it }
        indexBounds[planObj.name]?.let { return it }
        val lowerName = planObj.name.trim().lowercase()
        val lowerLayer = planObj.layerName.trim().lowercase()
        var semanticMerged: SpatialRect? = null
        var layerMerged: SpatialRect? = null
        for (layer in project.layers) {
            if (!layer.isVisible || layer.isBackgroundFill) continue
            val frame = layer.frames.getOrNull(frameIndex) ?: continue
            val isTargetLayer = lowerLayer.isNotEmpty() && layer.name.trim().lowercase() == lowerLayer
            for (el in frame.elements) {
                if (el.isEraser) continue
                val b = SpatialGridEngine.computeElementBounds(el) ?: continue
                val semanticMatch = el.label?.trim()?.lowercase() == lowerName ||
                    el.partId?.trim()?.lowercase() == lowerName ||
                    el.characterId?.trim()?.lowercase() == lowerName ||
                    el.groupId?.trim()?.lowercase()?.removePrefix("grp_") == lowerName
                if (semanticMatch) {
                    semanticMerged = if (semanticMerged == null) b else semanticMerged.union(b)
                } else if (isTargetLayer) {
                    layerMerged = if (layerMerged == null) b else layerMerged.union(b)
                }
            }
        }
        return semanticMerged ?: layerMerged
    }
}
