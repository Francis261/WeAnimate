package com.example.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.viewModelScope
import com.example.data.model.ExportFormat
import com.example.data.model.ExportResolution
import com.example.data.model.ExportedMovie
import com.example.data.model.FrameData
import com.example.data.model.ProjectData
import com.example.data.model.SceneTransition
import com.example.data.model.SpriteSheetLayout
import com.example.engine.AudioMixerEngine
import com.example.engine.CanvasRenderer
import com.example.engine.ContactSheetExporter
import com.example.engine.GifEncoder
import com.example.engine.Mp4Exporter
import com.example.engine.SceneSequenceEngine
import com.example.engine.SpriteSheetExporter
import com.example.engine.TagTrackerEngine
import com.example.engine.TimelapseEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

internal fun EditorViewModel.exportContactSheetPngImpl(exportTrimmedOnly: Boolean = false) {
    val state = _uiState.value
    val project = state.project ?: return
    val (rangeStart, rangeEnd) = project.resolveExportFrameRange(
        activeLayerIndex = state.activeLayerIndex,
        linkTrimAllLayers = state.linkTrimAllLayers,
        exportTrimmedOnly = exportTrimmedOnly,
    )
    val rangeFrames = (rangeStart..rangeEnd).toList()
    val baseSheetProject = TagTrackerEngine.filterProjectForExport(project)
    val sheetProject = if (exportTrimmedOnly && rangeFrames.size < baseSheetProject.frameCount) {
        baseSheetProject.copy(
            frameCount = rangeFrames.size,
            layers = baseSheetProject.layers.map { l ->
                val newTrimStart = l.trimStartFrame?.let { (it - rangeStart).coerceIn(0, rangeFrames.lastIndex) }
                val newTrimEnd = l.trimEndFrame?.let { (it - rangeStart).coerceIn(newTrimStart ?: 0, rangeFrames.lastIndex) }
                l.copy(
                    frames = rangeFrames.map { idx -> l.frames.getOrNull(idx) ?: FrameData() },
                    trimStartFrame = newTrimStart,
                    trimEndFrame = newTrimEnd,
                )
            },
            loopInFrame = null,
            loopOutFrame = null,
        )
    } else baseSheetProject
    _uiState.update { it.copy(isBusy = true, showLayerCleanupDialog = false) }
    viewModelScope.launch {
        val file = withContext(Dispatchers.IO) {
            runCatching {
                val out = File(repository.exportsDir, "${project.title.replace(" ", "_")}_sheet_${System.currentTimeMillis()}.png")
                ContactSheetExporter.exportContactSheet(sheetProject, out, columns = 4)
            }.getOrNull()
        }
        _uiState.update { it.copy(isBusy = false) }
        if (file != null) {
            showStatus("Saved Contact Sheet PNG (${file.name})")
        } else {
            showStatus("Could not render contact sheet")
        }
    }
}

internal fun EditorViewModel.runQuickBatchExportImpl() {
    val project = _uiState.value.project ?: return
    stopPlayback()
    _uiState.update { it.copy(showLayerCleanupDialog = false, isBusy = true) }
    viewModelScope.launch {
        val doneCount = withContext(Dispatchers.IO) {
            var saved = 0
            val filteredProj = TagTrackerEngine.filterProjectForExport(project)
            val outSheet = File(repository.exportsDir, "${project.title.replace(" ", "_")}_batch_sheet_${System.currentTimeMillis()}.png")
            if (runCatching { ContactSheetExporter.exportContactSheet(filteredProj, outSheet, 4) }.isSuccess) saved++
            val gifOut = File(repository.exportsDir, "${project.title.replace(" ", "_")}_batch_${System.currentTimeMillis()}.gif")
            val gifW = 360
            val gifH = (gifW / filteredProj.aspectRatio.coerceIn(0.5f, 2f)).toInt().coerceAtLeast(16)
            val baseDelayCentis = (100.0 / filteredProj.fps.coerceIn(1, 50)).roundToInt().coerceAtLeast(2)
            val gifDelays = (0 until filteredProj.frameCount).map { idx ->
                (baseDelayCentis * filteredProj.effectiveHoldForFrame(idx)).coerceAtLeast(2)
            }
            val encoded = runCatching {
                GifEncoder.encode(
                    outputFile = gifOut,
                    width = gifW,
                    height = gifH,
                    fps = filteredProj.fps,
                    loopForever = true,
                    frameCount = filteredProj.frameCount,
                    frameProvider = { idx ->
                        CanvasRenderer.renderProjectFrameToBitmap(
                            project = filteredProj,
                            frameIndex = idx,
                            width = gifW,
                            height = gifH,
                            applyCamera = true,
                        )
                    },
                    frameDelaysCentis = gifDelays,
                )
            }.isSuccess
            if (encoded) saved++
            saved
        }
        _uiState.update { it.copy(isBusy = false) }
        showStatus("Batch export saved $doneCount assets (Contact Sheet + GIF)!")
    }
}

internal fun EditorViewModel.exportAnimationImpl(
    format: ExportFormat,
    resolution: ExportResolution,
    fps: Int,
    loopCount: Int,
    spriteLayout: SpriteSheetLayout = SpriteSheetLayout.GRID,
    transparentSpriteBg: Boolean = false,
    watermarkText: String = "",
    aspectOverride: Float? = null,
    exportAllScenes: Boolean = true,
    exportTrimmedOnly: Boolean = false,
) {
    val snapshot = _uiState.value
    val project = snapshot.project ?: return
    val activeLayerIdx = snapshot.activeLayerIndex
    val linkAll = snapshot.linkTrimAllLayers
    stopPlayback()
    _uiState.update { it.copy(exportState = ExportUiState.Rendering(format, 0.02f)) }

    viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val shortEdge = resolution.shortEdge
                val targetAspect = (aspectOverride ?: project.aspectRatio).coerceIn(0.4f, 2.5f)
                val (rawW, rawH) = if (targetAspect >= 1f) {
                    (shortEdge * targetAspect).toInt() to shortEdge
                } else {
                    shortEdge to (shortEdge / targetAspect).toInt()
                }
                val maxEdge = when (format) {
                    ExportFormat.GIF -> 640
                    ExportFormat.SPRITE_SHEET -> 512
                    ExportFormat.MP4, ExportFormat.TIMELAPSE -> 1920
                }
                val scale = if (maxOf(rawW, rawH) > maxEdge) maxEdge.toFloat() / maxOf(rawW, rawH) else 1f
                var outW = (((rawW * scale).toInt() / 2) * 2).coerceAtLeast(16)
                var outH = (((rawH * scale).toInt() / 2) * 2).coerceAtLeast(16)

                val safeTitle = project.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24).ifBlank { "animation" }
                val prefix = if (format == ExportFormat.TIMELAPSE) "${safeTitle}_timelapse" else safeTitle
                val fileName = "${prefix}_${System.currentTimeMillis()}.${format.extension}"
                val outFile = File(repository.exportsDir, fileName)

                val allScenesList = project.normalizedScenes()
                val stitchAllScenes = !exportTrimmedOnly && exportAllScenes && allScenesList.size > 1 && (format == ExportFormat.MP4 || format == ExportFormat.GIF)

                val (rangeStart, rangeEnd) = project.resolveExportFrameRange(
                    activeLayerIndex = activeLayerIdx,
                    linkTrimAllLayers = linkAll,
                    exportTrimmedOnly = exportTrimmedOnly,
                )
                val rangeFrames = (rangeStart..rangeEnd).toList()

                val renderSceneFrame: (ProjectData, Int) -> Bitmap = { targetProj, fIdx ->
                    val exportProj = TagTrackerEngine.filterProjectForExport(targetProj)
                    val bmp = CanvasRenderer.renderProjectFrameToBitmap(
                        project = exportProj,
                        frameIndex = fIdx,
                        width = outW,
                        height = outH,
                        includeOnionSkin = false,
                        includeGrid = false,
                        applyCamera = true,
                    )
                    if (watermarkText.isNotBlank() && format != ExportFormat.SPRITE_SHEET) {
                        CanvasRenderer.drawWatermark(bmp, watermarkText)
                    }
                    bmp
                }

                data class ExportStep(
                    val isTransition: Boolean,
                    val sceneProj: ProjectData,
                    val localFrame: Int,
                    val holdCount: Int,
                    val nextSceneProj: ProjectData? = null,
                    val transition: SceneTransition = SceneTransition.CUT,
                    val progress: Float = 0f,
                )

                val stitchSteps = if (stitchAllScenes) {
                    buildList {
                        allScenesList.forEachIndexed { sIdx, scene ->
                            val sProj = project.projectWithActiveScene(allScenesList, sIdx)
                            for (fIdx in 0 until scene.frameCount) {
                                add(ExportStep(false, sProj, fIdx, sProj.effectiveHoldForFrame(fIdx)))
                            }
                            if (sIdx < allScenesList.lastIndex && scene.transitionOut != SceneTransition.CUT) {
                                val nextProj = project.projectWithActiveScene(allScenesList, sIdx + 1)
                                val trFrames = scene.transitionFrames.coerceIn(2, 12)
                                for (tIdx in 1..trFrames) {
                                    val prog = tIdx.toFloat() / (trFrames + 1).toFloat()
                                    add(
                                        ExportStep(
                                            isTransition = true,
                                            sceneProj = sProj,
                                            localFrame = (scene.frameCount - 1).coerceAtLeast(0),
                                            holdCount = 1,
                                            nextSceneProj = nextProj,
                                            transition = scene.transitionOut,
                                            progress = prog,
                                        )
                                    )
                                }
                            }
                        }
                    }
                } else emptyList()

                val frameProvider: (Int) -> Bitmap = { idx ->
                    if (stitchAllScenes && stitchSteps.isNotEmpty()) {
                        val step = stitchSteps[idx.coerceIn(0, stitchSteps.lastIndex)]
                        if (step.isTransition && step.nextSceneProj != null) {
                            val fromBmp = renderSceneFrame(step.sceneProj, step.localFrame)
                            val toBmp = renderSceneFrame(step.nextSceneProj, 0)
                            val blended = SceneSequenceEngine.renderTransitionBitmap(fromBmp, toBmp, step.transition, step.progress)
                            fromBmp.recycle()
                            toBmp.recycle()
                            blended
                        } else {
                            renderSceneFrame(step.sceneProj, step.localFrame)
                        }
                    } else {
                        renderSceneFrame(project, idx)
                    }
                }

                val expandedIndices = if (stitchAllScenes && stitchSteps.isNotEmpty()) {
                    buildList {
                        stitchSteps.forEachIndexed { globalIdx, st ->
                            repeat(st.holdCount) { add(globalIdx) }
                        }
                    }
                } else {
                    buildList {
                        for (i in rangeFrames) {
                            repeat(project.effectiveHoldForFrame(i)) { add(i) }
                        }
                    }
                }

                var exportedFrameCount = expandedIndices.size

                when (format) {
                    ExportFormat.GIF -> {
                        val baseDelay = (100.0 / fps.coerceIn(1, 50)).roundToInt().coerceAtLeast(2)
                        if (stitchAllScenes && stitchSteps.isNotEmpty()) {
                            val delays = stitchSteps.map { (baseDelay * it.holdCount).coerceAtLeast(2) }
                            GifEncoder.encode(
                                outputFile = outFile,
                                width = outW,
                                height = outH,
                                fps = fps,
                                loopForever = true,
                                frameCount = stitchSteps.size,
                                frameProvider = { idx -> frameProvider(idx) },
                                frameDelaysCentis = delays,
                                onProgress = { prog ->
                                    _uiState.update { it.copy(exportState = ExportUiState.Rendering(format, prog)) }
                                },
                            )
                            exportedFrameCount = stitchSteps.size
                        } else {
                            val delays = rangeFrames.map { idx ->
                                (baseDelay * project.effectiveHoldForFrame(idx)).coerceAtLeast(2)
                            }
                            GifEncoder.encode(
                                outputFile = outFile,
                                width = outW,
                                height = outH,
                                fps = fps,
                                loopForever = true,
                                frameCount = rangeFrames.size,
                                frameProvider = { localIdx -> renderSceneFrame(project, rangeFrames[localIdx]) },
                                frameDelaysCentis = delays,
                                onProgress = { prog ->
                                    _uiState.update { it.copy(exportState = ExportUiState.Rendering(format, prog)) }
                                },
                            )
                            exportedFrameCount = rangeFrames.size
                        }
                    }
                    ExportFormat.MP4 -> {
                        val tmpMixedAudio = File(repository.exportsDir, "mix_${System.currentTimeMillis()}.m4a")
                        val audioFilteredProject = TagTrackerEngine.filterProjectForExport(project)
                        val mixedAudio = runCatching {
                            AudioMixerEngine.buildMixedAudioFile(
                                outputM4a = tmpMixedAudio,
                                project = audioFilteredProject,
                                exportFps = fps,
                                exportAllScenes = stitchAllScenes,
                                loopCount = loopCount.coerceAtLeast(1),
                            )
                        }.getOrNull()
                        val audioPath = mixedAudio?.absolutePath
                            ?: audioFilteredProject.audioTrack?.takeIf { !it.isMuted }?.filePath
                        try {
                            Mp4Exporter.encode(
                                outputFile = outFile,
                                width = outW,
                                height = outH,
                                fps = fps,
                                loopCount = loopCount,
                                frameCount = if (stitchAllScenes) stitchSteps.size else project.frameCount,
                                frameProvider = frameProvider,
                                expandedFrameIndices = expandedIndices,
                                audioFilePath = audioPath,
                                onProgress = { prog ->
                                    _uiState.update { it.copy(exportState = ExportUiState.Rendering(format, prog)) }
                                },
                            )
                        } finally {
                            tmpMixedAudio.delete()
                        }
                        exportedFrameCount = expandedIndices.size * loopCount.coerceAtLeast(1)
                    }
                    ExportFormat.TIMELAPSE -> {
                        val totalSteps = TimelapseEngine.totalStepCount(project, rangeStart, rangeEnd)
                        Mp4Exporter.encode(
                            outputFile = outFile,
                            width = outW,
                            height = outH,
                            fps = fps.coerceIn(6, 24),
                            loopCount = 1,
                            frameCount = totalSteps,
                            frameProvider = { stepIdx ->
                                TimelapseEngine.renderStep(project, stepIdx, outW, outH, rangeStart, rangeEnd)
                            },
                            onProgress = { prog ->
                                _uiState.update { it.copy(exportState = ExportUiState.Rendering(format, prog)) }
                            },
                        )
                        exportedFrameCount = totalSteps
                    }
                    ExportFormat.SPRITE_SHEET -> {
                        val slicedProject = if (exportTrimmedOnly && rangeFrames.size < project.frameCount) {
                            project.copy(
                                frameCount = rangeFrames.size,
                                layers = project.layers.map { l ->
                                    val newTrimStart = l.trimStartFrame?.let { (it - rangeStart).coerceIn(0, rangeFrames.lastIndex) }
                                    val newTrimEnd = l.trimEndFrame?.let { (it - rangeStart).coerceIn(newTrimStart ?: 0, rangeFrames.lastIndex) }
                                    l.copy(
                                        frames = rangeFrames.map { idx -> l.frames.getOrNull(idx) ?: FrameData() },
                                        trimStartFrame = newTrimStart,
                                        trimEndFrame = newTrimEnd,
                                    )
                                },
                                loopInFrame = null,
                                loopOutFrame = null,
                            )
                        } else project
                        val exportSafeProject = TagTrackerEngine.filterProjectForExport(slicedProject)
                        val (sheetW, sheetH) = SpriteSheetExporter.encode(
                            outputFile = outFile,
                            project = exportSafeProject,
                            cellWidth = outW,
                            cellHeight = outH,
                            layout = spriteLayout,
                            transparentBg = transparentSpriteBg,
                            onProgress = { prog ->
                                _uiState.update { it.copy(exportState = ExportUiState.Rendering(format, prog)) }
                            },
                        )
                        outW = sheetW
                        outH = sheetH
                        exportedFrameCount = slicedProject.frameCount
                    }
                }

                val thumbFile = File(repository.exportsDir, "thumb_${System.currentTimeMillis()}.png")
                val thumbBmp = CanvasRenderer.renderProjectFrameToBitmap(
                    project = project,
                    frameIndex = ((rangeStart + rangeEnd) / 2).coerceIn(0, (project.frameCount - 1).coerceAtLeast(0)),
                    width = 360,
                    height = (360f / project.aspectRatio).toInt().coerceIn(200, 640),
                    includeOnionSkin = false,
                    includeGrid = false,
                    applyCamera = true,
                )
                FileOutputStream(thumbFile).use { out ->
                    thumbBmp.compress(Bitmap.CompressFormat.PNG, 90, out)
                }
                thumbBmp.recycle()

                val movie = ExportedMovie(
                    projectId = project.id,
                    title = if (format == ExportFormat.TIMELAPSE) "${project.title} (Timelapse)" else project.title,
                    format = format,
                    filePath = outFile.absolutePath,
                    thumbnailPath = thumbFile.absolutePath,
                    width = outW,
                    height = outH,
                    fps = fps,
                    frameCount = exportedFrameCount,
                    fileSizeBytes = outFile.length(),
                )
                repository.recordExportedMovie(movie)
                movie
            }
        }

        result.fold(
            onSuccess = { movie -> _uiState.update { it.copy(exportState = ExportUiState.Completed(movie)) } },
            onFailure = { error ->
                _uiState.update {
                    it.copy(exportState = ExportUiState.Error(error.message ?: "Export failed. Try a lower resolution."))
                }
            },
        )
    }
}
