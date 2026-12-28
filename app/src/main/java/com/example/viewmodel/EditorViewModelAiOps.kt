package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.example.ai.AiArtStylePreset
import com.example.ai.AiImageQuality
import com.example.ai.AiImageStudioEngine
import com.example.ai.AiMediaMode
import com.example.ai.AiMediaRequest
import com.example.ai.AiMotionPreset
import com.example.ai.AiToolExecutionBadge
import com.example.ai.AiToolKind
import com.example.ai.SpriteGridSpec
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import com.example.data.model.SymbolItem
import com.example.engine.AiSpriteSheetEngine
import com.example.engine.AssetCategory
import com.example.engine.CanvasRenderer
import com.example.ui.components.AiAssetGeneratorMode
import com.example.ui.components.AiAssetUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

internal data class AiMediaExecutionResult(
    val primaryImagePath: String? = null,
    val framePaths: List<String> = emptyList(),
    val isCutout: Boolean = false,
    val title: String = "",
    val fps: Int = 12,
    val badges: List<AiToolExecutionBadge> = emptyList(),
    val errors: List<String> = emptyList(),
)

/**
 * Unified AI Studio asset & clip generator supporting:
 * - Studio Art (Nano Banana 2.1 / Pro transparent cutout PNG assets)
 * - Animated Clip (single-shot 4/6/8-frame sprite sheet sliced & auto-centered)
 * - Editable Vector Art (cel-shaded layered StrokeElements)
 */
fun EditorViewModel.generateAiStudioAsset(
    prompt: String,
    category: AssetCategory,
    mode: AiAssetGeneratorMode,
    quality: AiImageQuality,
    style: AiArtStylePreset,
    motion: AiMotionPreset,
    spriteFrames: Int,
    removeBg: Boolean,
) {
    val cleanPrompt = prompt.trim()
    if (cleanPrompt.isEmpty()) return
    when (mode) {
        AiAssetGeneratorMode.VECTOR -> {
            generateAiAsset(cleanPrompt, category)
        }
        AiAssetGeneratorMode.STUDIO_ART -> {
            viewModelScope.launch {
                val label = if (quality == AiImageQuality.STUDIO_PRO) {
                    "Painting 2K Studio Pro asset (30–90s)…"
                } else {
                    "Painting Studio Art asset (20–60s)…"
                }
                _uiState.update { it.copy(aiAssetUiState = AiAssetUiState.Loading(label)) }
                var rawBmp: Bitmap? = null
                var finalBmp: Bitmap? = null
                try {
                    rawBmp = AiImageStudioEngine.generateCutoutAsset(
                        userPrompt = cleanPrompt,
                        style = style,
                        categoryLabel = category.label,
                        quality = quality,
                        forCutoutBg = removeBg,
                    )
                    val savedPath = withContext(Dispatchers.IO) {
                        val processed = if (removeBg) {
                            AiSpriteSheetEngine.extractCleanCutoutAsset(rawBmp, tryMlKitIfNeeded = true)
                        } else {
                            rawBmp
                        }
                        finalBmp = processed
                        val dir = File(getApplication<Application>().filesDir, "ai_assets").apply { mkdirs() }
                        val outFile = File(dir, "ai_asset_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.png")
                        FileOutputStream(outFile).use { fos ->
                            processed.compress(Bitmap.CompressFormat.PNG, 95, fos)
                        }
                        outFile.absolutePath
                    }
                    _uiState.update {
                        it.copy(
                            aiAssetUiState = AiAssetUiState.RasterSuccess(
                                name = cleanPrompt.take(24),
                                filePath = savedPath,
                                category = category,
                                styleLabel = style.label,
                                qualityLabel = quality.label,
                                transparentBg = removeBg,
                            )
                        )
                    }
                } catch (e: TimeoutCancellationException) {
                    Log.e("EditorViewModelAiOps", "Studio Art asset timed out", e)
                    _uiState.update {
                        it.copy(aiAssetUiState = AiAssetUiState.Error("Generation timed out. Try Fast quality or a simpler prompt."))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("EditorViewModelAiOps", "Studio Art asset failed", e)
                    _uiState.update {
                        it.copy(aiAssetUiState = AiAssetUiState.Error(formatAiError(e)))
                    }
                } finally {
                    if (finalBmp != null && finalBmp !== rawBmp && !finalBmp!!.isRecycled) {
                        finalBmp!!.recycle()
                    }
                    if (rawBmp != null && !rawBmp.isRecycled) rawBmp.recycle()
                }
            }
        }
        AiAssetGeneratorMode.ANIMATED_CLIP -> {
            viewModelScope.launch {
                val grid = SpriteGridSpec.forCount(spriteFrames)
                val label = "Rendering ${grid.frameCount}-frame ${quality.label} animation clip (35–95s)…"
                _uiState.update { it.copy(aiAssetUiState = AiAssetUiState.Loading(label)) }
                var sheetBmp: Bitmap? = null
                try {
                    sheetBmp = AiImageStudioEngine.generateSpriteSheetClip(
                        userPrompt = cleanPrompt,
                        style = style,
                        motion = motion,
                        grid = grid,
                        quality = quality,
                        removeBg = removeBg,
                    )
                    val sliced = withContext(Dispatchers.IO) {
                        val dir = File(getApplication<Application>().filesDir, "ai_assets").apply { mkdirs() }
                        AiSpriteSheetEngine.processAndSaveSpriteSheet(
                            sheet = sheetBmp,
                            grid = grid,
                            outputDir = dir,
                            removeBg = removeBg,
                            autoCenter = removeBg,
                            prefix = "ai_clip",
                        )
                    }
                    // Preview bitmaps are decoded cleanly by UI from file paths to avoid leaking Bitmaps in StateFlow.
                    sliced.previewBitmaps.forEach { if (!it.isRecycled) it.recycle() }
                    _uiState.update {
                        it.copy(
                            aiAssetUiState = AiAssetUiState.AnimatedClipSuccess(
                                name = cleanPrompt.take(24),
                                framePaths = sliced.framePaths,
                                fps = (_uiState.value.project?.fps ?: 12).coerceIn(6, 16),
                                styleLabel = style.label,
                                motionLabel = motion.label,
                                qualityLabel = quality.label,
                                transparentBg = removeBg,
                            )
                        )
                    }
                } catch (e: TimeoutCancellationException) {
                    Log.e("EditorViewModelAiOps", "Animated clip generation timed out", e)
                    _uiState.update {
                        it.copy(aiAssetUiState = AiAssetUiState.Error("Clip generation timed out. Try 4 frames or Fast quality."))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("EditorViewModelAiOps", "Animated clip generation failed", e)
                    _uiState.update {
                        it.copy(aiAssetUiState = AiAssetUiState.Error(formatAiError(e)))
                    }
                } finally {
                    if (sheetBmp != null && !sheetBmp.isRecycled) sheetBmp.recycle()
                }
            }
        }
    }
}

fun EditorViewModel.addAiRasterAssetToCanvas(filePath: String, name: String) {
    if (filePath.isBlank() || !File(filePath).exists()) {
        showStatus("Generated asset file not found")
        return
    }
    val state = _uiState.value
    val targetFrame = state.currentFrameIndex
    commitMutation(recordUndo = true, historyLabel = "AI Asset Layer") { proj ->
        val frames = List(proj.frameCount) { idx ->
            if (idx == targetFrame || proj.frameCount <= 1) FrameData(backgroundImagePath = filePath) else FrameData()
        }
        val layer = LayerData(
            name = name.take(24).ifBlank { "AI Asset" },
            frames = frames,
            staticImagePath = filePath,
        )
        proj.copy(layers = proj.layers + layer)
    }
    _uiState.update { st ->
        val count = st.project?.layers?.size ?: 1
        st.copy(
            activeLayerIndex = (count - 1).coerceAtLeast(0),
            showAiAssetDialog = false,
            showAiStudioDialog = false,
        )
    }
    showStatus("Added \"$name\" layer to canvas!")
}

fun EditorViewModel.saveAiRasterAssetToMyAssets(filePath: String, name: String, transparentBg: Boolean) {
    if (filePath.isBlank() || !File(filePath).exists()) {
        showStatus("Generated asset file not found")
        return
    }
    val sym = SymbolItem(
        name = name.take(24).ifBlank { "AI Asset" },
        elements = emptyList(),
        imagePath = filePath,
        isTransparentBg = transparentBg,
    )
    val updated = listOf(sym) + _uiState.value.symbols
    repository.saveSymbols(updated)
    _uiState.update { it.copy(symbols = updated) }
    showStatus("Saved \"${sym.name}\" to My Assets")
}

fun EditorViewModel.addAiAnimatedClipToTimeline(
    framePaths: List<String>,
    name: String,
    fps: Int = 12,
) {
    val valid = framePaths.filter { File(it).exists() }
    if (valid.isEmpty()) {
        showStatus("Animated clip frames not found")
        return
    }
    val startIdx = _uiState.value.currentFrameIndex
    commitMutation(recordUndo = true, historyLabel = "AI Animated Clip") { proj ->
        val neededCount = maxOf(proj.frameCount, startIdx + valid.size).coerceAtMost(96)
        val resizedExisting = proj.layers.map { layer ->
            val padded = layer.frames.toMutableList()
            while (padded.size < neededCount) padded.add(FrameData())
            layer.copy(frames = padded.take(neededCount))
        }
        val clipLayer = AiSpriteSheetEngine.buildAnimatedLayerFromPaths(
            layerName = name.ifBlank { "AI Clip" },
            framePaths = valid,
            projectFrameCount = neededCount,
            startFrameIndex = if (startIdx + valid.size <= neededCount) startIdx else 0,
            loopAcrossTimeline = true,
        )
        proj.copy(
            frameCount = neededCount,
            fps = fps.coerceIn(6, 24),
            layers = resizedExisting + clipLayer,
        )
    }
    _uiState.update { st ->
        val count = st.project?.layers?.size ?: 1
        st.copy(
            activeLayerIndex = (count - 1).coerceAtLeast(0),
            showAiAssetDialog = false,
            showAiStudioDialog = false,
        )
    }
    showStatus("Added ${valid.size}-frame animated clip \"${name.ifBlank { "AI Clip" }}\"!")
}

fun EditorViewModel.saveAiAnimatedClipToMyAssets(
    framePaths: List<String>,
    name: String,
    fps: Int = 12,
    transparentBg: Boolean = true,
) {
    val valid = framePaths.filter { File(it).exists() }
    if (valid.isEmpty()) {
        showStatus("Animated clip frames not found")
        return
    }
    val sym = AiSpriteSheetEngine.buildAnimatedSymbolFromPaths(
        name = name.ifBlank { "AI Clip" },
        framePaths = valid,
        fps = fps,
        transparentBg = transparentBg,
    )
    val updated = listOf(sym) + _uiState.value.symbols
    repository.saveSymbols(updated)
    _uiState.update { it.copy(symbols = updated) }
    showStatus("Saved animated asset \"${sym.name}\" (${valid.size}F)")
}

/**
 * Executes structured AI Director media requests (BACKGROUND, CUTOUT_ASSET, SPRITE_CLIP, RESTYLE_FRAME)
 * with honest error propagation and zero mock fallback art.
 */
internal suspend fun EditorViewModel.executeAiMediaRequests(
    requests: List<AiMediaRequest>,
    projectAspectRatio: Float,
    attachedFrameBitmap: Bitmap?,
): AiMediaExecutionResult {
    var primaryImagePath: String? = null
    var framePaths: List<String> = emptyList()
    var isCutout = false
    var resultTitle = ""
    val resultFps = (_uiState.value.project?.fps ?: 12).coerceIn(6, 24)
    val badges = mutableListOf<AiToolExecutionBadge>()
    val errors = mutableListOf<String>()
    val dir = File(getApplication<Application>().filesDir, "ai_assets").apply { mkdirs() }

    for (req in requests) {
        val statusMsg = when (req.mediaMode) {
            AiMediaMode.SPRITE_CLIP -> "Generating ${req.spriteFrames}-frame ${req.quality.label} animation clip (35–95s)…"
            AiMediaMode.CUTOUT_ASSET -> "Creating ${req.quality.label} transparent cutout asset…"
            AiMediaMode.RESTYLE_FRAME -> "Restyling frame in ${req.artStyle.label} (${req.quality.label})…"
            AiMediaMode.BACKGROUND -> "Painting ${req.quality.label} background plate…"
        }
        _uiState.update { it.copy(aiThinkingLabel = statusMsg) }
        var bmp: Bitmap? = null
        var processedBmp: Bitmap? = null
        try {
            when (req.mediaMode) {
                AiMediaMode.SPRITE_CLIP -> {
                    val grid = SpriteGridSpec.forCount(req.spriteFrames)
                    bmp = AiImageStudioEngine.generateSpriteSheetClip(
                        userPrompt = req.prompt,
                        style = req.artStyle,
                        motion = req.motion,
                        grid = grid,
                        quality = req.quality,
                        removeBg = req.removeBg,
                    )
                    val sliced = withContext(Dispatchers.IO) {
                        AiSpriteSheetEngine.processAndSaveSpriteSheet(
                            sheet = bmp,
                            grid = grid,
                            outputDir = dir,
                            removeBg = req.removeBg,
                            autoCenter = req.removeBg,
                            prefix = "ai_clip",
                        )
                    }
                    sliced.previewBitmaps.forEach { if (!it.isRecycled) it.recycle() }
                    framePaths = sliced.framePaths
                    primaryImagePath = sliced.framePaths.firstOrNull()
                    isCutout = req.removeBg
                    resultTitle = req.layerName.ifBlank { req.prompt.take(22) }
                    badges.add(
                        AiToolExecutionBadge(
                            kind = AiToolKind.GENERATE_IMAGE_ASSET,
                            title = "Generated ${grid.frameCount}F Clip",
                            detail = "${req.artStyle.label} · ${req.quality.label}${if (req.removeBg) " · Cutout" else ""}",
                            succeeded = true,
                        )
                    )
                }
                AiMediaMode.CUTOUT_ASSET -> {
                    bmp = AiImageStudioEngine.generateCutoutAsset(
                        userPrompt = req.prompt,
                        style = req.artStyle,
                        categoryLabel = "Character / Prop",
                        quality = req.quality,
                        forCutoutBg = req.removeBg,
                    )
                    val savedPath = withContext(Dispatchers.IO) {
                        val out = if (req.removeBg) {
                            AiSpriteSheetEngine.extractCleanCutoutAsset(bmp, tryMlKitIfNeeded = true)
                        } else bmp
                        processedBmp = out
                        val file = File(dir, "ai_cutout_${System.currentTimeMillis()}.png")
                        FileOutputStream(file).use { fos ->
                            out.compress(Bitmap.CompressFormat.PNG, 95, fos)
                        }
                        file.absolutePath
                    }
                    primaryImagePath = savedPath
                    isCutout = req.removeBg
                    resultTitle = req.layerName.ifBlank { req.prompt.take(22) }
                    badges.add(
                        AiToolExecutionBadge(
                            kind = AiToolKind.GENERATE_IMAGE_ASSET,
                            title = "Generated Cutout Asset",
                            detail = "${req.artStyle.label} · ${req.quality.label}",
                            succeeded = true,
                        )
                    )
                }
                AiMediaMode.RESTYLE_FRAME -> {
                    val sourceFrame = attachedFrameBitmap ?: run {
                        val p = _uiState.value.project ?: throw IllegalStateException("No open project frame to restyle.")
                        val fi = _uiState.value.currentFrameIndex.coerceIn(0, (p.frameCount - 1).coerceAtLeast(0))
                        withContext(Dispatchers.Default) {
                            val w = 640
                            val h = (w / projectAspectRatio.coerceIn(0.5f, 2f)).toInt().coerceIn(320, 960)
                            CanvasRenderer.renderProjectFrameToBitmap(p, fi, w, h, includeOnionSkin = false, includeGrid = false, applyCamera = true)
                        }
                    }
                    bmp = AiImageStudioEngine.restyleOrAdvanceFrame(
                        referenceFrame = sourceFrame,
                        instruction = req.prompt,
                        projectAspectRatio = projectAspectRatio,
                        style = req.artStyle,
                        quality = req.quality,
                        asNextPose = req.prompt.contains("next pose", ignoreCase = true) || req.prompt.contains("in-between", ignoreCase = true),
                    )
                    if (attachedFrameBitmap == null && !sourceFrame.isRecycled) sourceFrame.recycle()
                    val savedPath = withContext(Dispatchers.IO) {
                        val file = File(dir, "ai_restyle_${System.currentTimeMillis()}.png")
                        FileOutputStream(file).use { fos ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
                        }
                        file.absolutePath
                    }
                    primaryImagePath = savedPath
                    isCutout = false
                    resultTitle = req.layerName.ifBlank { "Restyled Frame" }
                    badges.add(
                        AiToolExecutionBadge(
                            kind = AiToolKind.GENERATE_IMAGE_ASSET,
                            title = "Restyled Frame",
                            detail = "${req.artStyle.label} · ${req.quality.label}",
                            succeeded = true,
                        )
                    )
                }
                AiMediaMode.BACKGROUND -> {
                    bmp = AiImageStudioEngine.generateBackgroundPlate(
                        userPrompt = req.prompt,
                        projectAspectRatio = projectAspectRatio,
                        style = req.artStyle,
                        quality = req.quality,
                    )
                    val savedPath = withContext(Dispatchers.IO) {
                        val file = File(dir, "ai_bg_${System.currentTimeMillis()}.png")
                        FileOutputStream(file).use { fos ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
                        }
                        file.absolutePath
                    }
                    primaryImagePath = savedPath
                    isCutout = false
                    resultTitle = req.layerName.ifBlank { "Painted BG" }
                    badges.add(
                        AiToolExecutionBadge(
                            kind = AiToolKind.GENERATE_IMAGE_ASSET,
                            title = "Painted Background",
                            detail = "${req.artStyle.label} · ${req.quality.label}",
                            succeeded = true,
                        )
                    )
                }
            }
        } catch (e: TimeoutCancellationException) {
            Log.e("EditorViewModelAiOps", "AI media generation timed out", e)
            badges.add(AiToolExecutionBadge(kind = AiToolKind.GENERATE_IMAGE_ASSET, title = "AI Media Timed Out", detail = "Model took too long.", succeeded = false))
            errors.add("Generation timed out. Try Fast quality or a shorter prompt.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("EditorViewModelAiOps", "AI media generation failed", e)
            val msg = formatAiError(e)
            badges.add(AiToolExecutionBadge(kind = AiToolKind.GENERATE_IMAGE_ASSET, title = "AI Media Failed", detail = msg.take(64), succeeded = false))
            errors.add(msg)
        } finally {
            if (processedBmp != null && processedBmp !== bmp && !processedBmp!!.isRecycled) processedBmp!!.recycle()
            if (bmp != null && !bmp.isRecycled) bmp.recycle()
        }
    }

    return AiMediaExecutionResult(
        primaryImagePath = primaryImagePath,
        framePaths = framePaths,
        isCutout = isCutout,
        title = resultTitle,
        fps = resultFps,
        badges = badges,
        errors = errors,
    )
}

private fun formatAiError(e: Exception): String {
    val raw = e.localizedMessage?.trim().orEmpty()
    val lower = raw.lowercase()
    return when {
        "quota" in lower || "billing" in lower || "blaze" in lower || "429" in lower ->
            "AI image generation requires an active Firebase Blaze plan / available quota. Details: ${raw.ifBlank { "Quota exceeded" }}"
        "app check" in lower ->
            "App Check rejected this request. Verify App Check configuration for this build."
        raw.isNotBlank() -> raw
        else -> "AI generation failed. Please check your connection and try again."
    }
}

internal data class AiFallbackExecutionOutcome(
    val mutatedProject: Boolean,
    val badges: List<AiToolExecutionBadge>,
    val block: com.example.ai.AiToolCallBlockItem,
    val observation: String,
)

internal suspend fun EditorViewModel.applyAiMediaDrawingFallback(
    currentProject: ProjectData,
    currentFrameIndex: Int,
    activeLayerIndex: Int,
    failedRequests: List<com.example.ai.AiMediaRequest>,
    editorContext: com.example.ai.AiToolEditorContext,
    errorReasons: List<String>,
    disabledMode: Boolean,
): AiFallbackExecutionOutcome {
    val fallbackCalls = com.example.ai.AiMediaFallbackPolicy.buildFallbackDrawingCalls(failedRequests)
    var appliedAutoBackdrop = false
    val badges = mutableListOf<AiToolExecutionBadge>()
    if (fallbackCalls.isNotEmpty()) {
        val fbOutcome = withContext(Dispatchers.Default) {
            com.example.ai.AiToolExecutor.executeBatch(
                initialProject = currentProject,
                currentFrameIndex = currentFrameIndex,
                activeLayerIndex = activeLayerIndex,
                calls = fallbackCalls,
                editorContext = editorContext,
            )
        }
        if (fbOutcome.updatedProject != currentProject) {
            commitMutation(recordUndo = true, historyLabel = "AI Drawing Fallback Backdrop") { fbOutcome.updatedProject }
            appliedAutoBackdrop = true
            badges.addAll(fbOutcome.badges)
        }
    }
    val block = com.example.ai.AiToolCallBlockItem(
        toolName = if (disabledMode) "GENERATE_IMAGE_ASSET" else "IMAGE_FALLBACK_DRAW",
        displayTitle = if (disabledMode) "Image Gen Off — Using Drawing Fallback" else "Continuing with Layered Drawing",
        category = if (disabledMode) "Media" else "Recovery",
        status = com.example.ai.AiToolCallStatus.SKIPPED,
        summary = if (appliedAutoBackdrop) {
            "Image gen unavailable — painted anime backdrop & continuing drawing."
        } else {
            "Image gen unavailable — continuing with Vision + native drawing tools."
        },
        detailLines = errorReasons.take(2),
    )
    val obs = com.example.ai.AiMediaFallbackPolicy.buildFallbackObservation(
        failedRequests = failedRequests,
        errorReasons = errorReasons,
        appliedAutoBackdrop = appliedAutoBackdrop,
    )
    return AiFallbackExecutionOutcome(
        mutatedProject = appliedAutoBackdrop,
        badges = badges,
        block = block,
        observation = obs,
    )
}

internal data class AiReviewStepOutcome(
    val observation: String,
    val contactSheetPath: String?,
    val videoBytesForAi: ByteArray?,
    val contactSheetBitmap: Bitmap?,
    val block: com.example.ai.AiToolCallBlockItem,
)

internal suspend fun EditorViewModel.runAiVideoReviewExport(
    project: ProjectData,
    request: com.example.ai.AiVideoReviewRequest,
    supportsVideoUnderstanding: Boolean,
): AiReviewStepOutcome {
    val reviewDir = File(getApplication<Application>().cacheDir, "ai_video_reviews")
    val artifact = withContext(Dispatchers.Default) {
        com.example.ai.AiVideoReviewEngine.exportReviewArtifact(
            project = project,
            request = request,
            outputDir = reviewDir,
        )
    }
    val videoBytes = if (supportsVideoUnderstanding) artifact.videoBytesForAi else null
    val contactBmp = if (videoBytes == null) artifact.contactSheetBitmap else {
        artifact.contactSheetBitmap?.recycle()
        null
    }
    val block = com.example.ai.AiToolCallBlockItem(
        toolName = "REVIEW_VIDEO_RESULT",
        displayTitle = "Video Review Ready · ${artifact.spec.label}",
        category = "Vision",
        status = com.example.ai.AiToolCallStatus.DONE,
        summary = when {
            videoBytes != null -> "Attached MP4 (${artifact.spec.totalFrames}F @ ${artifact.spec.fps}fps) for video understanding"
            contactBmp != null -> "Attached contact-sheet filmstrip (${artifact.spec.totalFrames}F @ ${artifact.spec.fps}fps)"
            else -> "Telemetry ready (${artifact.spec.totalFrames}F @ ${artifact.spec.fps}fps)"
        },
        detailLines = listOf(artifact.report.summaryText),
    )
    return AiReviewStepOutcome(
        observation = artifact.summaryObservation,
        contactSheetPath = artifact.contactSheetPath,
        videoBytesForAi = videoBytes,
        contactSheetBitmap = contactBmp,
        block = block,
    )
}

