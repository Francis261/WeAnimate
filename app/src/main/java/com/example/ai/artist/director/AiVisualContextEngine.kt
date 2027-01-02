package com.example.ai.artist.director

import android.graphics.Bitmap
import android.graphics.Color
import com.example.ai.artist.AiStudioInspector
import com.example.ai.artist.AnimationTaskManager
import com.example.ai.artist.ArtistInspectionRequest
import com.example.ai.artist.ArtistLayerRole
import com.example.ai.artist.ArtistViewportMode
import com.example.data.model.ProjectData
import com.example.engine.AnimationQcEngine
import com.example.engine.QcSeverity
import java.util.LinkedHashMap
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * Provides real rendered previous/current/next frame previews (with bounded LRU caching
 * to avoid redundant re-rendering and memory leaks) and runs geometric + visual continuity
 * checks across adjacent frames.
 */
object AiVisualContextEngine {

    private const val MAX_CACHED_PREVIEWS = 16

    private data class CacheKey(
        val projectId: String,
        val revision: Long,
        val layerId: String,
        val frameIndex: Int,
        val mode: ArtistViewportMode,
    )

    private val bitmapCache: LinkedHashMap<CacheKey, Bitmap> =
        object : LinkedHashMap<CacheKey, Bitmap>(MAX_CACHED_PREVIEWS, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, Bitmap>?): Boolean {
                val shouldRemove = size > MAX_CACHED_PREVIEWS
                if (shouldRemove) {
                    eldest?.value?.let { bmp ->
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                }
                return shouldRemove
            }
        }

    fun clearCache() {
        synchronized(bitmapCache) {
            bitmapCache.values.forEach { if (!it.isRecycled) it.recycle() }
            bitmapCache.clear()
        }
    }

    fun getOrRenderPreview(
        project: ProjectData,
        frameIndex: Int,
        revision: Long,
        layerId: String = "",
        mode: ArtistViewportMode = ArtistViewportMode.FULL_CANVAS,
    ): Pair<Bitmap, Boolean> {
        val key = CacheKey(project.id, revision, layerId, frameIndex, mode)
        synchronized(bitmapCache) {
            val cached = bitmapCache[key]
            if (cached != null && !cached.isRecycled) {
                return cached to true
            }
        }
        val rendered = AiStudioInspector.renderInspectionBitmap(
            project = project,
            frameIndex = frameIndex,
            request = ArtistInspectionRequest(
                mode = mode,
                layerName = layerId,
                reason = "Visual context preview",
            ),
        )
        synchronized(bitmapCache) {
            bitmapCache[key] = rendered
        }
        return rendered to false
    }

    /**
     * Renders a fresh (non-cached) post-drawing frame or contact sheet directly from the
     * newly updated [ProjectData] for post-drawing vision inspection.
     * Caller owns the returned [Bitmap] and must recycle it when done.
     */
    fun renderPostDrawingReviewBitmap(
        project: ProjectData,
        frameIndices: List<Int>,
        targetLayerId: String = "",
    ): Bitmap {
        val maxFrame = (project.frameCount - 1).coerceAtLeast(0)
        val uniqueFrames = frameIndices.map { it.coerceIn(0, maxFrame) }.distinct().sorted()
        val mode = if (uniqueFrames.size > 1) ArtistViewportMode.CONTACT_SHEET else ArtistViewportMode.FULL_CANVAS
        val focusFrame = uniqueFrames.firstOrNull() ?: 0
        return AiStudioInspector.renderInspectionBitmap(
            project = project,
            frameIndex = focusFrame,
            request = ArtistInspectionRequest(
                mode = mode,
                layerName = targetLayerId,
                reason = "Post-drawing visual inspection",
            ),
        )
    }

    /**
     * Authoritative visual-context payload prepared for a single AI provider call.
     * Distinguishes honestly between an image actually attached to the model request
     * vs. a structured text/geometry fallback (non-vision model or unchanged frame skip).
     */
    data class ProviderVisualContext(
        val bitmap: Bitmap?,
        val ownsBitmap: Boolean, // true if caller must NOT recycle cached LRU entry (always false for LRU hits)
        val wasImageAttached: Boolean,
        val skippedUnchangedUpload: Boolean,
        val visualSignature: String,
        val mode: ArtistViewportMode,
        val adjacentPreview: AdjacentFramePreview?,
        val structuredGeometrySummary: String,
    )

    fun buildProviderVisualContext(
        project: ProjectData,
        frameIndex: Int,
        projectRevision: Long,
        targetLayerId: String,
        requestedMode: ArtistViewportMode,
        supportsVision: Boolean,
        lastSentSignature: String?,
        forceUpload: Boolean = false,
        stageRole: ArtistLayerRole? = null,
        stageTitle: String = "",
    ): ProviderVisualContext {
        // The attached image must be the REAL composition the model just produced.
        // Previously every frame > 0 silently swapped the full canvas for an onion-skin
        // render, so the model never saw its own output and could not judge it.
        // Onion skin remains available whenever the model explicitly asks for it via
        // INSPECT_CANVAS(mode="ONION_SKIN").
        val effectiveMode = requestedMode

        val sig = "${project.id}|rev=$projectRevision|layer=$targetLayerId|f=$frameIndex|mode=${effectiveMode.name}"
        val shouldRenderAdjacentOnion = supportsVision &&
            (forceUpload || lastSentSignature != sig) &&
            effectiveMode == ArtistViewportMode.ONION_SKIN &&
            targetLayerId.isNotBlank()

        val adjPreview = if (targetLayerId.isNotBlank()) {
            buildAdjacentFramePreview(
                project = project,
                layerId = targetLayerId,
                frameIndex = frameIndex,
                projectRevision = projectRevision,
                renderBitmaps = shouldRenderAdjacentOnion,
            )
        } else null

        val structured = buildString {
            val layer = project.layers.firstOrNull { it.id == targetLayerId }
            append("VISUAL_CONTEXT(mode=${effectiveMode.name}, f=${frameIndex + 1}/${project.frameCount}")
            if (layer != null) append(", layer=\"${layer.name}\"")
            append("): ")
            adjPreview?.previousSummary?.let { pStats ->
                append("prevF=${pStats.frameIndex + 1}(els=${pStats.elementCount}")
                if (pStats.centroidX != null && pStats.centroidY != null) {
                    append(", center=(%.2f,%.2f)".format(Locale.US, pStats.centroidX, pStats.centroidY))
                }
                append("); ")
            }
            adjPreview?.currentSummary?.let { cStats ->
                append("currF=${cStats.frameIndex + 1}(els=${cStats.elementCount}")
                if (cStats.centroidX != null && cStats.centroidY != null) {
                    append(", center=(%.2f,%.2f)".format(Locale.US, cStats.centroidX, cStats.centroidY))
                }
                append(")")
            }
            if (adjPreview != null && adjPreview.geometricDeltaHint.isNotBlank()) {
                append(" | ${adjPreview.geometricDeltaHint}")
            }
            val activeGridRes = com.example.ai.artist.spatial.SpatialContextFormatter.resolveAdaptiveGridResolution(
                stageRole = stageRole,
                stageTitle = stageTitle,
                inspectionMode = effectiveMode,
                isFrameEmpty = com.example.ai.artist.spatial.SpatialContextFormatter.isFrameEmpty(project, frameIndex),
            )
            val spatialSummary = com.example.ai.artist.spatial.SpatialContextFormatter.buildSpatialContextSummary(
                project = project,
                frameIndex = frameIndex,
                resolution = activeGridRes,
                maxChars = 640,
            )
            if (spatialSummary.isNotBlank()) {
                append("\n")
                append(spatialSummary)
            }
        }

        if (!supportsVision) {
            return ProviderVisualContext(
                bitmap = null,
                ownsBitmap = false,
                wasImageAttached = false,
                skippedUnchangedUpload = false,
                visualSignature = sig,
                mode = effectiveMode,
                adjacentPreview = adjPreview,
                structuredGeometrySummary = "[Non-vision model — structured geometry fallback] $structured",
            )
        }

        if (!forceUpload && lastSentSignature == sig) {
            return ProviderVisualContext(
                bitmap = null,
                ownsBitmap = false,
                wasImageAttached = false,
                skippedUnchangedUpload = true,
                visualSignature = sig,
                mode = effectiveMode,
                adjacentPreview = adjPreview,
                structuredGeometrySummary = "[Frame unchanged since last visual send — skipped duplicate upload] $structured",
            )
        }

        val rendered = if (shouldRenderAdjacentOnion && adjPreview?.onionSkinBitmap != null && !adjPreview.onionSkinBitmap.isRecycled) {
            adjPreview.onionSkinBitmap
        } else {
            val (bmp, _) = getOrRenderPreview(
                project = project,
                frameIndex = frameIndex,
                revision = projectRevision,
                layerId = if (effectiveMode == ArtistViewportMode.ONION_SKIN || effectiveMode == ArtistViewportMode.SINGLE_LAYER) targetLayerId else "",
                mode = effectiveMode,
            )
            bmp
        }
        return ProviderVisualContext(
            bitmap = rendered,
            ownsBitmap = false, // owned by LRU cache — do NOT recycle in caller!
            wasImageAttached = !rendered.isRecycled,
            skippedUnchangedUpload = false,
            visualSignature = sig,
            mode = effectiveMode,
            adjacentPreview = adjPreview,
            structuredGeometrySummary = structured,
        )
    }

    fun buildAdjacentFramePreview(
        project: ProjectData,
        layerId: String,
        frameIndex: Int,
        projectRevision: Long,
        renderBitmaps: Boolean = true,
    ): AdjacentFramePreview {
        val maxFrame = (project.frameCount - 1).coerceAtLeast(0)
        val fi = frameIndex.coerceIn(0, maxFrame)
        val prevIdx = if (fi > 0) fi - 1 else null
        val nextIdx = if (fi < maxFrame) fi + 1 else null
        val prevSum = prevIdx?.let { AiFrameManager.getFrameContents(project, layerId, it) }
        val curSum = AiFrameManager.getFrameContents(project, layerId, fi)
        val nextSum = nextIdx?.let { AiFrameManager.getFrameContents(project, layerId, it) }

        var anyFromCache = false
        var onionBmp: Bitmap? = null
        var prevBmp: Bitmap? = null
        var nextBmp: Bitmap? = null
        if (renderBitmaps) {
            val (oBmp, oCached) = getOrRenderPreview(project, fi, projectRevision, layerId, ArtistViewportMode.ONION_SKIN)
            onionBmp = oBmp
            anyFromCache = oCached
            if (prevIdx != null) {
                val (pBmp, pCached) = getOrRenderPreview(project, prevIdx, projectRevision, layerId, ArtistViewportMode.SINGLE_LAYER)
                prevBmp = pBmp
                anyFromCache = anyFromCache && pCached
            }
            if (nextIdx != null && nextSum != null && nextSum.elementCount > 0) {
                val (nBmp, _) = getOrRenderPreview(project, nextIdx, projectRevision, layerId, ArtistViewportMode.SINGLE_LAYER)
                nextBmp = nBmp
            }
        }
        val deltaHint = buildGeometricDeltaHint(prevSum, curSum)
        return AdjacentFramePreview(
            layerId = layerId,
            currentFrameIndex = fi,
            previousFrameIndex = prevIdx,
            nextFrameIndex = nextIdx,
            previousSummary = prevSum,
            currentSummary = curSum,
            nextSummary = nextSum,
            onionSkinBitmap = onionBmp,
            previousBitmap = prevBmp,
            nextBitmap = nextBmp,
            geometricDeltaHint = deltaHint,
            fromCache = anyFromCache,
        )
    }

    /**
     * Runs real geometric & palette continuity analysis across a layer's frame range, catching
     * position jumps, scale drift, proportion drift, color shifts, empty gaps, and duplicate layers.
     */
    fun analyzeContinuity(
        project: ProjectData,
        layerId: String,
        projectRevision: Long,
        frameRange: IntRange = 0 until project.frameCount.coerceAtLeast(1),
        maxJumpPerFrame: Float = 0.28f,
        maxScaleRatioDrift: Float = 0.35f,
    ): ContinuityReport {
        val layer = project.layers.firstOrNull { it.id == layerId }
            ?: return ContinuityReport(
                projectId = project.id,
                projectRevision = projectRevision,
                layerId = layerId,
                layerName = "",
                analyzedFrameRange = frameRange,
                defects = listOf(
                    ContinuityDefect(
                        kind = ContinuityDefectKind.LAYER_MISMATCH,
                        layerId = layerId,
                        layerName = "",
                        frameIndex = frameRange.first,
                        severity = "BLOCKER",
                        message = "Layer $layerId no longer exists in project.",
                        suggestedFix = "Reconcile layer registry and rebind to the active layer ID.",
                    )
                ),
            )
        val defects = mutableListOf<ContinuityDefect>()
        val summaries = frameRange.mapNotNull { idx ->
            AiFrameManager.getFrameContents(project, layer.id, idx)
        }
        val firstPop = summaries.indexOfFirst { it.elementCount > 0 || it.hasBackgroundImage }
        val lastPop = summaries.indexOfLast { it.elementCount > 0 || it.hasBackgroundImage }

        // Check duplicate layer names
        val dupes = AnimationTaskManager.detectDuplicateLayers(project)
        val normKey = AnimationTaskManager.normalizeLayerKey(layer.name)
        if (normKey.isNotEmpty() && (dupes[normKey]?.size ?: 0) > 1) {
            defects.add(
                ContinuityDefect(
                    kind = ContinuityDefectKind.DUPLICATE_LAYER,
                    layerId = layer.id,
                    layerName = layer.name,
                    frameIndex = 0,
                    severity = "WARNING",
                    message = "Multiple layers share normalized name \"$normKey\": ${dupes[normKey]?.joinToString(", ")}",
                    suggestedFix = "Reuse stable layerId=${layer.id} instead of creating duplicate layers.",
                )
            )
        }

        if (firstPop >= 0 && lastPop >= firstPop) {
            // Check empty gaps inside populated sequence
            for (i in firstPop..lastPop) {
                val s = summaries[i]
                if (s.elementCount == 0 && !s.hasBackgroundImage) {
                    defects.add(
                        ContinuityDefect(
                            kind = ContinuityDefectKind.MISSING_FRAME_GAP,
                            layerId = layer.id,
                            layerName = layer.name,
                            frameIndex = s.frameIndex,
                            severity = "BLOCKER",
                            message = "Empty gap at F${s.frameIndex + 1} inside active sequence on \"${layer.name}\".",
                            suggestedFix = "Draw the missing breakdown/in-between on \"${layer.name}\" F${s.frameIndex + 1} using onion skin from F${s.frameIndex}.",
                        )
                    )
                }
            }
        }

        var prev: FrameContentsSummary? = null
        val refHeight = summaries.firstOrNull { (it.bboxHeight ?: 0f) > 0.02f }?.bboxHeight
        val refWidth = summaries.firstOrNull { (it.bboxWidth ?: 0f) > 0.02f }?.bboxWidth
        val refColors = summaries.firstOrNull { it.dominantColorsHex.isNotEmpty() }?.dominantColorsHex?.toSet().orEmpty()

        for (cur in summaries) {
            if (cur.elementCount == 0) continue
            if (prev != null && prev.centroidX != null && prev.centroidY != null && cur.centroidX != null && cur.centroidY != null) {
                val dx = cur.centroidX - prev.centroidX
                val dy = cur.centroidY - prev.centroidY
                val dist = hypot(dx, dy)
                if (dist > maxJumpPerFrame) {
                    defects.add(
                        ContinuityDefect(
                            kind = ContinuityDefectKind.POSITION_JUMP,
                            layerId = layer.id,
                            layerName = layer.name,
                            frameIndex = cur.frameIndex,
                            previousFrameIndex = prev.frameIndex,
                            severity = "BLOCKER",
                            measuredValue = dist,
                            tolerance = maxJumpPerFrame,
                            message = "Large position jump (${"%.2f".format(Locale.ROOT, dist)}) on \"${layer.name}\" from F${prev.frameIndex + 1} to F${cur.frameIndex + 1}.",
                            suggestedFix = "Shift F${cur.frameIndex + 1} pose closer to F${prev.frameIndex + 1} centroid (${"%.2f".format(Locale.ROOT, prev.centroidX)},${"%.2f".format(Locale.ROOT, prev.centroidY)}) or add an in-between frame.",
                        )
                    )
                }
            }
            if (refHeight != null && cur.bboxHeight != null && refHeight > 0.02f) {
                val ratioDiff = abs(cur.bboxHeight - refHeight) / refHeight
                if (ratioDiff > maxScaleRatioDrift) {
                    defects.add(
                        ContinuityDefect(
                            kind = ContinuityDefectKind.SCALE_DRIFT,
                            layerId = layer.id,
                            layerName = layer.name,
                            frameIndex = cur.frameIndex,
                            previousFrameIndex = prev?.frameIndex ?: -1,
                            severity = "WARNING",
                            measuredValue = ratioDiff,
                            tolerance = maxScaleRatioDrift,
                            message = "Height drift (${(ratioDiff * 100).toInt()}%) on \"${layer.name}\" F${cur.frameIndex + 1} vs reference frame.",
                            suggestedFix = "Normalize character height closer to ${"%.2f".format(Locale.ROOT, refHeight)} to maintain consistent proportions.",
                        )
                    )
                }
            }
            if (refWidth != null && refHeight != null && cur.bboxWidth != null && cur.bboxHeight != null && cur.bboxHeight > 0.02f && refHeight > 0.02f) {
                val refAspect = refWidth / refHeight
                val curAspect = cur.bboxWidth / cur.bboxHeight
                val aspectDrift = abs(curAspect - refAspect) / max(refAspect, 0.1f)
                if (aspectDrift > 0.65f) {
                    defects.add(
                        ContinuityDefect(
                            kind = ContinuityDefectKind.PROPORTION_DRIFT,
                            layerId = layer.id,
                            layerName = layer.name,
                            frameIndex = cur.frameIndex,
                            previousFrameIndex = prev?.frameIndex ?: -1,
                            severity = "WARNING",
                            measuredValue = aspectDrift,
                            tolerance = 0.65f,
                            message = "Aspect/proportion change (${(aspectDrift * 100).toInt()}%) on \"${layer.name}\" F${cur.frameIndex + 1}.",
                            suggestedFix = "Verify limb separation and body proportions against F${(prev?.frameIndex ?: 0) + 1}.",
                        )
                    )
                }
            }
            if (refColors.isNotEmpty() && cur.dominantColorsHex.isNotEmpty()) {
                val curColors = cur.dominantColorsHex.toSet()
                val sharesAny = curColors.any { c -> refColors.any { r -> colorDistance(c, r) < 90 } }
                if (!sharesAny) {
                    defects.add(
                        ContinuityDefect(
                            kind = ContinuityDefectKind.COLOR_SHIFT,
                            layerId = layer.id,
                            layerName = layer.name,
                            frameIndex = cur.frameIndex,
                            previousFrameIndex = prev?.frameIndex ?: -1,
                            severity = "WARNING",
                            message = "Sudden color shift on \"${layer.name}\" F${cur.frameIndex + 1} (no palette color matches reference).",
                            suggestedFix = "Recolor F${cur.frameIndex + 1} using the character's established palette.",
                        )
                    )
                }
            }
            prev = cur
        }
        return ContinuityReport(
            projectId = project.id,
            projectRevision = projectRevision,
            layerId = layer.id,
            layerName = layer.name,
            analyzedFrameRange = frameRange,
            defects = defects,
        )
    }

    /**
     * Separate 3-pillar quality evaluation:
     * 1. Technical correctness (geometry, layers, frames, QC blockers)
     * 2. Artistic correctness (palette, silhouette/readability rubric, character consistency)
     * 3. Animation correctness (continuity, jumps, scale drift, empty gaps, foot contacts)
     */
    fun evaluateQuality(
        project: ProjectData,
        plan: AnimationPlan?,
        frameIndex: Int,
        projectRevision: Long,
        visualReviewPerformed: Boolean,
        visualReviewSource: String = if (visualReviewPerformed) "DETERMINISTIC_GEOMETRY" else "UNREVIEWED",
        visionInspection: VisionInspectionRecord? = null,
    ): AiDirectorQualityEvaluation {
        val qcReport = AnimationQcEngine.evaluateProject(project, frameIndex)
        val nonBgLayers = project.layers.filter { !it.isBackgroundFill && it.isVisible }
        val continuityReports = nonBgLayers.map { layer ->
            analyzeContinuity(
                project = project,
                layerId = layer.id,
                projectRevision = projectRevision,
                frameRange = 0 until project.frameCount.coerceAtLeast(1),
            )
        }
        val techBlockers = qcReport.findings.filter { it.severity == QcSeverity.BLOCKER }
        val technicalPassed = techBlockers.isEmpty() && qcReport.passedGate
        val technicalScore = qcReport.score

        val animDefects = continuityReports.flatMap { it.defects }
        val animBlockers = animDefects.filter { it.severity == "BLOCKER" }
        val animationScore = if (continuityReports.isEmpty()) 100 else continuityReports.map { it.score }.average().toInt()
        val animationPassed = animBlockers.isEmpty() && animationScore >= 60

        // NEVER report VISION_MODEL unless a confirmed post-drawing VisionInspectionRecord
        // proves capability + actual image delivery + actual inspection for this exact revision!
        val confirmedVision = visionInspection != null &&
            visionInspection.isConfirmedVisionReviewForRevision(projectRevision)
        val honestSource = when {
            confirmedVision -> "VISION_MODEL"
            visualReviewPerformed -> if (visualReviewSource == "UNREVIEWED") "UNREVIEWED" else "DETERMINISTIC_GEOMETRY"
            else -> "UNREVIEWED"
        }
        val visionFindings = if (confirmedVision) visionInspection!!.findings else emptyList()
        val visionBlockers = visionFindings.filter { it.severity == "BLOCKER" }
        val visionPassed = if (confirmedVision) visionInspection!!.passed && visionBlockers.isEmpty() else true

        val colorDefects = animDefects.count { it.kind == ContinuityDefectKind.COLOR_SHIFT || it.kind == ContinuityDefectKind.PROPORTION_DRIFT }
        val visionPenalty = visionBlockers.size * 25 + visionFindings.count { it.severity == "WARNING" } * 8
        val artisticScore = (technicalScore - colorDefects * 12 - visionPenalty).coerceIn(0, 100)
        val artisticPassed = visionPassed && artisticScore >= 60 && (nonBgLayers.isNotEmpty() || plan?.actionKind == DirectorActionKind.SCENE)

        val allDefects = buildList {
            techBlockers.forEach { add("[Technical] ${it.message}") }
            animDefects.forEach { add("[Continuity/${it.severity}] ${it.message}") }
            visionFindings.forEach { f ->
                val fTag = if (f.frameIndex >= 0) " F${f.frameIndex + 1}" else ""
                add("[Vision/${f.severity}$fTag] ${f.message}")
            }
        }
        val suggestedFixes = (animDefects.map { it.suggestedFix } + visionFindings.map { it.suggestedFix })
            .filter { it.isNotBlank() }
            .distinct()
            .take(6)

        val effectiveRecord = visionInspection ?: VisionInspectionRecord(
            visualCapabilitySupported = false,
            imageDelivered = false,
            actualInspectionPerformed = false,
            source = honestSource,
            projectRevision = projectRevision,
            passed = technicalPassed && artisticPassed && animationPassed,
            summary = when (honestSource) {
                "DETERMINISTIC_GEOMETRY" -> "Deterministic geometry & QC inspection only (no post-drawing vision model inspection executed)."
                else -> "Unreviewed."
            },
        )

        val status = when {
            !technicalPassed || !animationPassed -> DirectorCompletionStatus.NEEDS_REVIEW
            !artisticPassed -> DirectorCompletionStatus.NEEDS_REVIEW
            confirmedVision -> DirectorCompletionStatus.ACCEPTED
            visualReviewPerformed && honestSource == "DETERMINISTIC_GEOMETRY" -> DirectorCompletionStatus.ACCEPTED
            else -> DirectorCompletionStatus.TECHNICALLY_COMPLETE
        }
        return AiDirectorQualityEvaluation(
            projectRevision = projectRevision,
            technicalScore = technicalScore,
            technicalPassed = technicalPassed,
            artisticScore = artisticScore,
            artisticPassed = artisticPassed,
            animationScore = animationScore,
            animationPassed = animationPassed,
            qcReport = qcReport,
            continuityReports = continuityReports,
            status = status,
            defectSummary = allDefects,
            suggestedFixes = suggestedFixes,
            visualReviewSource = honestSource,
            visionInspection = effectiveRecord.copy(source = honestSource),
        )
    }

    private fun buildGeometricDeltaHint(prev: FrameContentsSummary?, cur: FrameContentsSummary?): String {
        if (prev == null || prev.elementCount == 0) return "No previous populated frame reference."
        if (cur == null || cur.elementCount == 0) {
            return "Prev F${prev.frameIndex + 1} centroid=(${fmt(prev.centroidX)},${fmt(prev.centroidY)}) bbox=${fmt(prev.bboxWidth)}x${fmt(prev.bboxHeight)} colors=${prev.dominantColorsHex.joinToString(",")}"
        }
        val dx = (cur.centroidX ?: 0f) - (prev.centroidX ?: 0f)
        val dy = (cur.centroidY ?: 0f) - (prev.centroidY ?: 0f)
        return "Delta vs F${prev.frameIndex + 1}: d=(${fmt(dx)},${fmt(dy)}) dist=${fmt(hypot(dx, dy))} " +
            "height=${fmt(prev.bboxHeight)}->${fmt(cur.bboxHeight)}"
    }

    private fun fmt(v: Float?): String = if (v == null) "n/a" else "%.2f".format(Locale.ROOT, v)

    private fun colorDistance(hexA: String, hexB: String): Int {
        val a = runCatching { Color.parseColor(hexA) }.getOrNull() ?: return 0
        val b = runCatching { Color.parseColor(hexB) }.getOrNull() ?: return 0
        return abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b))
    }
}
