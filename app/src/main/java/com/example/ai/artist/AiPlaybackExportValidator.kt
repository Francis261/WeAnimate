package com.example.ai.artist

import com.example.data.model.ProjectData
import java.io.File
import kotlin.math.abs

/**
 * Structured issue emitted by [AiPlaybackExportValidator] during the Part 12
 * playback and export validation loop.
 */
data class PlaybackExportIssue(
    val code: String,
    val severity: AiDefectSeverity,
    val message: String,
    val fixSuggestion: String,
    val frameIndex: Int = -1,
    val layerId: String = "",
)

/**
 * Metrics gathered from validating the full animation timeline and export readiness.
 */
data class PlaybackExportMetrics(
    val frameCount: Int,
    val fps: Int,
    val durationSec: Float,
    val blankFrames: Int,
    val driftedBackgroundFrames: Int,
    val staticFramePairs: Int,
    val missingObjectCount: Int,
    val missingAssetFiles: Int,
    val hasCameraAnimation: Boolean,
    val visibleLayerCount: Int,
)

/**
 * Complete result of validating a project for playback and video/GIF export.
 */
data class PlaybackExportValidationReport(
    val passed: Boolean,
    val issues: List<PlaybackExportIssue>,
    val metrics: PlaybackExportMetrics,
) {
    val blockingIssues: List<PlaybackExportIssue> get() = issues.filter { it.severity.isBlocking }

    val summaryText: String
        get() = buildString {
            val status = if (passed) "PASSED" else "NEEDS_FIX"
            append("PLAYBACK/EXPORT VALIDATION [$status] (${metrics.frameCount}F @ ${metrics.fps}fps, ")
            append(String.format(java.util.Locale.ROOT, "%.2fs", metrics.durationSec))
            append(")")
            if (issues.isNotEmpty()) {
                append(" · ")
                append(issues.take(5).joinToString("; ") { "${it.code}: ${it.message}" })
            } else {
                append(" · no blank frames, background stable, motion & assets verified.")
            }
        }

    val retryGuidance: String
        get() = blockingIssues.joinToString("\n") { "- [${it.code}] ${it.message} -> ${it.fixSuggestion}" }
}

/**
 * Part 12 — Deterministic Playback & Export Validation Loop.
 *
 * Inspects the full project timeline after artwork generation (and before declaring
 * completion or exporting) to catch:
 * - Blank/empty frames that would flash during playback
 * - Background drift across frames relative to the accepted scene background
 * - Frozen/static animation sequences where moving layers never change
 * - Missing object/character frames (popping in and out)
 * - Dangling raster asset files (`fillBitmapPath`) that would fail or render blank on export
 * - Invalid FPS / frame dimensions / zero visible layers
 * - Out-of-bounds camera keyframes
 */
object AiPlaybackExportValidator {

    fun validateProject(
        project: ProjectData,
        scene: AiArtistSceneModel = AiArtistSceneModel(),
        checkAssetFilesOnDisk: Boolean = true,
        requireMotionWhenMultiFrame: Boolean = true,
    ): PlaybackExportValidationReport {
        val issues = mutableListOf<PlaybackExportIssue>()
        val frameCount = project.frameCount.coerceAtLeast(0)
        val fps = project.fps
        val durationSec = if (fps > 0 && frameCount > 0) frameCount.toFloat() / fps.toFloat() else 0f

        if (frameCount <= 0) {
            issues.add(
                PlaybackExportIssue(
                    code = "NO_FRAMES",
                    severity = AiDefectSeverity.CRITICAL,
                    message = "Project has no animation frames.",
                    fixSuggestion = "Create at least 1 frame before playback or export.",
                )
            )
        }
        if (fps !in 1..60) {
            issues.add(
                PlaybackExportIssue(
                    code = "INVALID_FPS",
                    severity = AiDefectSeverity.HIGH,
                    message = "Project FPS ($fps) is outside valid export range (1..60).",
                    fixSuggestion = "Set project FPS between 6 and 30 for standard animation export.",
                )
            )
        }
        val visibleLayers = project.layers.filter { it.isVisible }
        if (visibleLayers.isEmpty()) {
            issues.add(
                PlaybackExportIssue(
                    code = "NO_VISIBLE_LAYERS",
                    severity = AiDefectSeverity.CRITICAL,
                    message = "All layers are hidden; export would be blank.",
                    fixSuggestion = "Unhide at least one artwork layer before exporting.",
                )
            )
        }

        // 1. Blank frame check
        val blankFrames = mutableListOf<Int>()
        for (f in 0 until frameCount) {
            val hasVisibleContent = visibleLayers.any { layer ->
                layer.frames.getOrNull(f)?.elements?.any { el ->
                    !el.isHidden && !el.isEraser && (el.points.isNotEmpty() || el.fillBitmapPath != null)
                } == true
            }
            if (!hasVisibleContent) blankFrames.add(f)
        }
        if (blankFrames.isNotEmpty()) {
            issues.add(
                PlaybackExportIssue(
                    code = "BLANK_FRAMES",
                    severity = if (blankFrames.size == frameCount) AiDefectSeverity.CRITICAL else AiDefectSeverity.HIGH,
                    message = "Blank frame(s) detected: ${blankFrames.take(8).joinToString(", ") { "F${it + 1}" }}.",
                    fixSuggestion = "Populate or hold artwork on every planned frame.",
                    frameIndex = blankFrames.first(),
                )
            )
        }

        // 2. Background drift check
        val drifted = if (scene.hasAcceptedBackground) {
            AiArtistSceneBuilder.detectBackgroundDrift(scene, project)
        } else {
            emptyList()
        }
        if (drifted.isNotEmpty()) {
            issues.add(
                PlaybackExportIssue(
                    code = "BACKGROUND_DRIFT",
                    severity = AiDefectSeverity.HIGH,
                    message = "Background changed on ${drifted.take(8).joinToString(", ") { "F${it + 1}" }}.",
                    fixSuggestion = "Restore the accepted background reference frame on drifted frames.",
                    frameIndex = drifted.first(),
                    layerId = scene.backgroundLayerId,
                )
            )
        }

        // 3. Static / frozen consecutive frame pairs check (composite content signatures)
        var staticPairs = 0
        if (frameCount > 1) {
            var prevSig: String? = null
            for (f in 0 until frameCount) {
                val frameSig = buildString {
                    visibleLayers.forEach { layer ->
                        val els = layer.frames.getOrNull(f)?.elements?.filter { !it.isHidden && !it.isEraser }.orEmpty()
                        append(layer.id).append('=')
                        append(AiArtistSceneBuilder.contentSignature(els))
                        append(';')
                    }
                    val cam = project.evaluateCamera(f)
                    append("cam=").append(cam.zoom).append(',').append(cam.centerX).append(',').append(cam.centerY).append(',').append(cam.rotationDeg)
                }
                if (prevSig != null && prevSig == frameSig) {
                    staticPairs++
                }
                prevSig = frameSig
            }
            val allFrozen = staticPairs == frameCount - 1
            if (requireMotionWhenMultiFrame && allFrozen) {
                issues.add(
                    PlaybackExportIssue(
                        code = "FROZEN_PLAYBACK",
                        severity = AiDefectSeverity.MEDIUM,
                        message = "All $frameCount consecutive frames are identical (no motion or camera move).",
                        fixSuggestion = "Animate moving layers across frames or add camera keyframes.",
                    )
                )
            }
        }

        // 4. Missing object frames across the synced scene model
        val missingObjects = if (scene.objects.isNotEmpty()) {
            AiArtistSceneBuilder.detectMissingObjectFrames(scene)
        } else {
            emptyMap()
        }
        missingObjects.entries.take(4).forEach { (objectId, missingFrames) ->
            val objName = scene.objectById(objectId)?.name ?: objectId
            issues.add(
                PlaybackExportIssue(
                    code = "OBJECT_POPPING",
                    severity = AiDefectSeverity.MEDIUM,
                    message = "\"$objName\" is missing on ${missingFrames.take(6).joinToString(", ") { "F${it + 1}" }}.",
                    fixSuggestion = "Hold or draw \"$objName\" consistently across every frame where it belongs.",
                    frameIndex = missingFrames.first(),
                )
            )
        }

        // 5. Export asset file integrity (fillBitmapPath)
        var missingAssetFiles = 0
        if (checkAssetFilesOnDisk) {
            val checked = HashSet<String>()
            project.layers.forEach { layer ->
                layer.frames.forEachIndexed { fIdx, frame ->
                    frame.elements.forEach { el ->
                        val path = el.fillBitmapPath ?: return@forEach
                        if (path.isNotBlank() && checked.add(path) && !File(path).exists()) {
                            missingAssetFiles++
                            issues.add(
                                PlaybackExportIssue(
                                    code = "MISSING_ASSET",
                                    severity = AiDefectSeverity.HIGH,
                                    message = "Referenced bitmap missing on \"${layer.name}\" F${fIdx + 1}: ${File(path).name}.",
                                    fixSuggestion = "Regenerate or remove the broken fill/cutout reference before exporting.",
                                    frameIndex = fIdx,
                                    layerId = layer.id,
                                )
                            )
                        }
                    }
                }
            }
        }

        // 6. Camera sanity check
        val hasCameraMove = project.cameraKeyframes.size >= 2 && run {
            val first = project.cameraKeyframes.first()
            project.cameraKeyframes.any {
                abs(it.zoom - first.zoom) > 0.01f ||
                    abs(it.centerX - first.centerX) > 0.01f ||
                    abs(it.centerY - first.centerY) > 0.01f ||
                    abs(it.rotationDeg - first.rotationDeg) > 0.5f
            }
        }
        project.cameraKeyframes.forEach { kf ->
            if (!kf.zoom.isFinite() || kf.zoom <= 0.05f || !kf.centerX.isFinite() || !kf.centerY.isFinite()) {
                issues.add(
                    PlaybackExportIssue(
                        code = "INVALID_CAMERA",
                        severity = AiDefectSeverity.HIGH,
                        message = "Invalid camera transform on F${kf.frameIndex + 1} (zoom=${kf.zoom}).",
                        fixSuggestion = "Reset or clamp camera zoom and center coordinates to valid finite values.",
                        frameIndex = kf.frameIndex,
                    )
                )
            }
        }

        val metrics = PlaybackExportMetrics(
            frameCount = frameCount,
            fps = fps,
            durationSec = durationSec,
            blankFrames = blankFrames.size,
            driftedBackgroundFrames = drifted.size,
            staticFramePairs = staticPairs,
            missingObjectCount = missingObjects.size,
            missingAssetFiles = missingAssetFiles,
            hasCameraAnimation = hasCameraMove,
            visibleLayerCount = visibleLayers.size,
        )
        return PlaybackExportValidationReport(
            passed = issues.none { it.severity.isBlocking },
            issues = issues,
            metrics = metrics,
        )
    }

    /**
     * Convenience validation + automatic remediation for background drift.
     * Returns the (possibly repaired) project and the final validation report.
     */
    fun validateAndRepair(
        project: ProjectData,
        scene: AiArtistSceneModel = AiArtistSceneModel(),
        checkAssetFilesOnDisk: Boolean = true,
    ): Pair<ProjectData, PlaybackExportValidationReport> {
        var working = project
        if (scene.hasAcceptedBackground) {
            val (repairedProj, repairedFrames) = AiArtistSceneBuilder.restoreAcceptedBackground(scene, working)
            if (repairedFrames.isNotEmpty()) {
                working = repairedProj
            }
        }
        val report = validateProject(
            project = working,
            scene = scene,
            checkAssetFilesOnDisk = checkAssetFilesOnDisk,
        )
        return working to report
    }
}
