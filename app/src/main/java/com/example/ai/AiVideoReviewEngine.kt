package com.example.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.data.model.ProjectData
import com.example.engine.CanvasRenderer
import com.example.engine.Mp4Exporter
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil

enum class AiVideoReviewScope {
    RANGE,
    SCENE,
    ALL,
}

data class AiVideoReviewRequest(
    val scope: AiVideoReviewScope = AiVideoReviewScope.ALL,
    val startFrame: Int = 0, // 0-based
    val durationFrames: Int = 0, // 0 = remaining frames in scope
    val sceneIndex: Int = -1, // 0-based for SCENE scope (-1 = active scene)
    val fpsOverride: Int = 0, // 0 = project/scene FPS
)

data class AiVideoReviewSegment(
    val sceneIndex: Int,
    val sceneName: String,
    val projectSnapshot: ProjectData,
    val frameIndices: List<Int>,
)

data class AiVideoReviewSpec(
    val scope: AiVideoReviewScope,
    val fps: Int,
    val segments: List<AiVideoReviewSegment>,
) {
    val totalFrames: Int get() = segments.sumOf { it.frameIndices.size }
    val label: String
        get() = when (scope) {
            AiVideoReviewScope.RANGE -> {
                val seg = segments.firstOrNull()
                if (seg != null && seg.frameIndices.isNotEmpty()) {
                    "F${seg.frameIndices.first() + 1}-F${seg.frameIndices.last() + 1} (${seg.sceneName})"
                } else {
                    "Range"
                }
            }
            AiVideoReviewScope.SCENE -> segments.firstOrNull()?.sceneName ?: "Active Scene"
            AiVideoReviewScope.ALL -> if (segments.size > 1) "All ${segments.size} Scenes ($totalFrames F)" else "Full Timeline ($totalFrames F)"
        }
}

data class AiVideoReviewQualityReport(
    val totalFrames: Int,
    val blankFrameLabels: List<String>,
    val flickeringLayers: List<String>,
    val staticFramePairs: Int,
    val hasCameraMove: Boolean,
    val sparseLayers: List<String>,
) {
    val summaryText: String
        get() = buildString {
            append("VIDEO REVIEW ($totalFrames frames): ")
            val issues = mutableListOf<String>()
            if (blankFrameLabels.isNotEmpty()) {
                issues.add("blank frames ${blankFrameLabels.take(6).joinToString(",")}")
            }
            if (flickeringLayers.isNotEmpty()) {
                issues.add("flickering/missing-frame layers [${flickeringLayers.take(5).joinToString(",")}] (hold backgrounds/props across ALL frames)")
            }
            if (staticFramePairs >= (totalFrames - 1).coerceAtLeast(1) && totalFrames > 1) {
                issues.add("all consecutive frames are identical (add pose motion, camera push-in, or particles)")
            } else if (staticFramePairs > totalFrames / 2 && totalFrames > 2) {
                issues.add("$staticFramePairs static frame pair(s) (increase key-pose contrast or tweening)")
            }
            if (!hasCameraMove && totalFrames >= 4) {
                issues.add("no camera keyframes (pair ADD_CAMERA_KEYFRAME start->end for anime depth)")
            }
            if (sparseLayers.isNotEmpty()) {
                issues.add("sparse 1-2 stroke layers [${sparseLayers.take(4).joinToString(",")}]")
            }
            if (issues.isEmpty()) {
                append("clean continuity, motion, layers & camera! Verify framing/contrast visually before finishing.")
            } else {
                append("Issues found -> ")
                append(issues.joinToString("; "))
                append(". Fix these before setting done=true!")
            }
        }
}

data class AiVideoReviewArtifact(
    val spec: AiVideoReviewSpec,
    val videoFilePath: String?,
    val videoBytesForAi: ByteArray?,
    val contactSheetPath: String?,
    val contactSheetBitmap: Bitmap?,
    val report: AiVideoReviewQualityReport,
    val summaryObservation: String,
)

/**
 * Exports lightweight review clips (MP4 + numbered contact-sheet filmstrip + continuity telemetry)
 * for ANY frame range, single scene, or ALL scenes so the AI agent can watch & critique its own animation.
 */
object AiVideoReviewEngine {

    const val MAX_INLINE_VIDEO_BYTES = 18 * 1024 * 1024
    const val MAX_REVIEW_FRAMES = 48
    private const val REVIEW_VIDEO_WIDTH = 320

    fun resolveReviewSpec(project: ProjectData, request: AiVideoReviewRequest): AiVideoReviewSpec {
        val scenes = project.normalizedScenes()
        val safeActiveIdx = project.activeSceneIndex.coerceIn(0, (scenes.size - 1).coerceAtLeast(0))
        val targetFps = (if (request.fpsOverride in 6..30) request.fpsOverride else project.fps).coerceIn(6, 30)

        val rawSegments = when (request.scope) {
            AiVideoReviewScope.RANGE -> {
                val targetSceneIdx = if (request.sceneIndex in scenes.indices) request.sceneIndex else safeActiveIdx
                val snap = project.projectWithActiveScene(scenes, targetSceneIdx)
                val maxIdx = (snap.frameCount - 1).coerceAtLeast(0)
                val start = request.startFrame.coerceIn(0, maxIdx)
                val count = if (request.durationFrames > 0) request.durationFrames else (snap.frameCount - start)
                val end = (start + count - 1).coerceIn(start, maxIdx)
                listOf(
                    AiVideoReviewSegment(
                        sceneIndex = targetSceneIdx,
                        sceneName = scenes[targetSceneIdx].name,
                        projectSnapshot = snap,
                        frameIndices = (start..end).toList(),
                    )
                )
            }
            AiVideoReviewScope.SCENE -> {
                val targetSceneIdx = if (request.sceneIndex in scenes.indices) request.sceneIndex else safeActiveIdx
                val snap = project.projectWithActiveScene(scenes, targetSceneIdx)
                listOf(
                    AiVideoReviewSegment(
                        sceneIndex = targetSceneIdx,
                        sceneName = scenes[targetSceneIdx].name,
                        projectSnapshot = snap,
                        frameIndices = List(snap.frameCount.coerceAtLeast(1)) { it },
                    )
                )
            }
            AiVideoReviewScope.ALL -> {
                scenes.mapIndexed { idx, scene ->
                    val snap = project.projectWithActiveScene(scenes, idx)
                    AiVideoReviewSegment(
                        sceneIndex = idx,
                        sceneName = scene.name,
                        projectSnapshot = snap,
                        frameIndices = List(snap.frameCount.coerceAtLeast(1)) { it },
                    )
                }
            }
        }

        // Down-sample cleanly if total frames exceed MAX_REVIEW_FRAMES so review stays fast & under 18MB.
        val flatCount = rawSegments.sumOf { it.frameIndices.size }
        val sampledSegments = if (flatCount <= MAX_REVIEW_FRAMES) {
            rawSegments
        } else {
            val stride = ceil(flatCount.toFloat() / MAX_REVIEW_FRAMES.toFloat()).toInt().coerceAtLeast(2)
            rawSegments.map { seg ->
                val picked = seg.frameIndices.filterIndexed { i, _ -> i % stride == 0 || i == seg.frameIndices.lastIndex }
                seg.copy(frameIndices = picked.ifEmpty { listOf(seg.frameIndices.first()) })
            }
        }
        return AiVideoReviewSpec(
            scope = request.scope,
            fps = targetFps,
            segments = sampledSegments,
        )
    }

    /**
     * Pure-Kotlin continuity & quality inspector (works both on-device and in JVM unit tests).
     */
    fun analyzeQuality(spec: AiVideoReviewSpec): AiVideoReviewQualityReport {
        val blankLabels = mutableListOf<String>()
        val flickering = mutableSetOf<String>()
        val sparse = mutableSetOf<String>()
        var staticPairs = 0
        var hasCameraMove = false
        var totalFrames = 0

        for (seg in spec.segments) {
            val proj = seg.projectSnapshot
            if (proj.cameraKeyframes.size >= 2) hasCameraMove = true
            val indices = seg.frameIndices
            totalFrames += indices.size

            // Track per-layer presence across the sampled frames to detect flicker / unheld backdrops
            if (indices.size >= 2) {
                for (layer in proj.layers) {
                    if (!layer.isVisible) continue
                    val presentCount = indices.count { fi ->
                        val f = layer.frames.getOrNull(fi)
                        f != null && (f.elements.isNotEmpty() || f.backgroundImagePath != null)
                    }
                    if (presentCount in 1 until indices.size) {
                        flickering.add(layer.name)
                    }
                    val totalStrokes = indices.sumOf { fi -> layer.frames.getOrNull(fi)?.elements?.size ?: 0 }
                    if (presentCount > 0 && totalStrokes / presentCount <= 2 &&
                        !layer.name.contains("Title", ignoreCase = true) &&
                        !layer.name.contains("Text", ignoreCase = true) &&
                        !layer.name.contains("Burst", ignoreCase = true)
                    ) {
                        sparse.add(layer.name)
                    }
                }
            }

            var prevSignature: String? = null
            for (fi in indices) {
                val hasVisibleContent = proj.layers.any { layer ->
                    if (!layer.isVisible) return@any false
                    val f = layer.frames.getOrNull(fi) ?: return@any false
                    f.elements.isNotEmpty() || f.backgroundImagePath != null
                }
                if (!hasVisibleContent) {
                    blankLabels.add(if (spec.segments.size > 1) "${seg.sceneName}:F${fi + 1}" else "F${fi + 1}")
                }
                val sig = buildString {
                    for (layer in proj.layers) {
                        if (!layer.isVisible) continue
                        val f = layer.frames.getOrNull(fi) ?: continue
                        append(layer.name)
                        append(':')
                        append(f.elements.size)
                        append(':')
                        append(f.backgroundImagePath.orEmpty())
                        append(':')
                        append(f.elements.firstOrNull()?.points?.firstOrNull()?.x ?: 0f)
                        append(':')
                        append(f.elements.firstOrNull()?.points?.firstOrNull()?.y ?: 0f)
                        append('|')
                    }
                }
                if (prevSignature != null && prevSignature == sig) {
                    staticPairs++
                }
                prevSignature = sig
            }
        }

        return AiVideoReviewQualityReport(
            totalFrames = totalFrames,
            blankFrameLabels = blankLabels,
            flickeringLayers = flickering.toList(),
            staticFramePairs = staticPairs,
            hasCameraMove = hasCameraMove,
            sparseLayers = sparse.toList(),
        )
    }

    /**
     * Renders both a compact MP4 clip (for Gemini video understanding) and a numbered
     * contact-sheet filmstrip PNG (for image-only vision models and chat preview).
     */
    fun exportReviewArtifact(
        project: ProjectData,
        request: AiVideoReviewRequest,
        outputDir: File,
    ): AiVideoReviewArtifact {
        outputDir.mkdirs()
        val spec = resolveReviewSpec(project, request)
        val report = analyzeQuality(spec)

        val flatFrames = buildList {
            for (seg in spec.segments) {
                for (fi in seg.frameIndices) {
                    add(Triple(seg.sceneName, seg.projectSnapshot, fi))
                }
            }
        }.ifEmpty {
            listOf(Triple(project.activeSceneName, project, 0))
        }

        val aspect = project.aspectRatio.coerceIn(0.5f, 2.0f)
        val videoW = ((REVIEW_VIDEO_WIDTH / 2) * 2).coerceAtLeast(160)
        val videoH = (((videoW / aspect).toInt() / 2) * 2).coerceIn(160, 540)

        val mp4File = File(outputDir, "ai_review_${System.currentTimeMillis()}.mp4")
        val mp4Ok = runCatching {
            Mp4Exporter.encode(
                outputFile = mp4File,
                width = videoW,
                height = videoH,
                fps = spec.fps,
                loopCount = 1,
                frameCount = flatFrames.size,
                frameProvider = { idx ->
                    val (_, snap, fi) = flatFrames[idx.coerceIn(0, flatFrames.lastIndex)]
                    CanvasRenderer.renderProjectFrameToBitmap(
                        project = snap,
                        frameIndex = fi,
                        width = videoW,
                        height = videoH,
                        includeOnionSkin = false,
                        includeGrid = false,
                        applyCamera = true,
                    )
                },
            )
            mp4File.exists() && mp4File.length() > 128L
        }.getOrDefault(false)

        val videoBytes = if (mp4Ok && mp4File.length() <= MAX_INLINE_VIDEO_BYTES) {
            runCatching { mp4File.readBytes() }.getOrNull()
        } else null

        val contactSheetResult = runCatching {
            renderReviewContactSheet(flatFrames, aspect, spec.label, spec.fps)
        }.getOrNull()
        val sheetPath = if (contactSheetResult != null) {
            val file = File(outputDir, "ai_review_sheet_${System.currentTimeMillis()}.jpg")
            runCatching {
                FileOutputStream(file).use { out ->
                    contactSheetResult.compress(Bitmap.CompressFormat.JPEG, 82, out)
                }
                file.absolutePath
            }.getOrNull()
        } else null

        val obs = buildString {
            append("Exported test review [${spec.label}] (${flatFrames.size}F @ ${spec.fps}fps")
            if (mp4Ok) append(", MP4 ready") else append(", MP4 skipped/unavailable -> filmstrip+telemetry ready")
            append("). ")
            append(report.summaryText)
        }

        return AiVideoReviewArtifact(
            spec = spec,
            videoFilePath = if (mp4Ok) mp4File.absolutePath else null,
            videoBytesForAi = videoBytes,
            contactSheetPath = sheetPath,
            contactSheetBitmap = contactSheetResult,
            report = report,
            summaryObservation = obs,
        )
    }

    private fun renderReviewContactSheet(
        flatFrames: List<Triple<String, ProjectData, Int>>,
        aspect: Float,
        label: String,
        fps: Int,
    ): Bitmap {
        val sample = if (flatFrames.size <= 16) flatFrames else {
            val step = ceil(flatFrames.size.toFloat() / 16f).toInt().coerceAtLeast(2)
            flatFrames.filterIndexed { i, _ -> i % step == 0 || i == flatFrames.lastIndex }.take(16)
        }
        val cols = when {
            sample.size <= 2 -> sample.size.coerceAtLeast(1)
            sample.size <= 6 -> 3
            else -> 4
        }
        val rows = ceil(sample.size.toFloat() / cols.toFloat()).toInt().coerceAtLeast(1)
        val cellW = 192
        val cellH = (cellW / aspect).toInt().coerceIn(110, 240)
        val pad = 12
        val labelH = 22
        val headerH = 44
        val totalW = pad + cols * (cellW + pad)
        val totalH = headerH + pad + rows * (cellH + labelH + pad)

        val sheet = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.parseColor("#0D0D14"))

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF1F71")
            textSize = 14f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A2A3B")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawText("AI Review · $label @ ${fps}fps", pad.toFloat(), 29f, headerPaint)

        sample.forEachIndexed { idx, (sceneName, snap, fi) ->
            val col = idx % cols
            val row = idx / cols
            val left = pad + col * (cellW + pad)
            val top = headerH + pad + row * (cellH + labelH + pad)
            val frameBmp = CanvasRenderer.renderProjectFrameToBitmap(
                project = snap,
                frameIndex = fi,
                width = cellW,
                height = cellH,
                includeOnionSkin = false,
                includeGrid = false,
                applyCamera = true,
            )
            val dst = RectF(left.toFloat(), top.toFloat(), (left + cellW).toFloat(), (top + cellH).toFloat())
            canvas.drawBitmap(frameBmp, null, dst, null)
            canvas.drawRect(dst, borderPaint)
            frameBmp.recycle()
            val frameTag = "${sceneName.take(10)} · F${fi + 1}"
            canvas.drawText(frameTag, (left + 4).toFloat(), (top + cellH + 16).toFloat(), labelPaint)
        }
        return sheet
    }
}
