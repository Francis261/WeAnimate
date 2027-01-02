package com.example.ai.artist

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import com.example.ai.artist.spatial.SpatialGridEngine
import com.example.ai.artist.spatial.SpatialGridResolution
import com.example.data.model.DrawingTool
import com.example.data.model.ProjectData
import com.example.data.model.SymbolItem
import com.example.engine.CanvasRenderer
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class StudioStateSnapshot(
    val projectTitle: String,
    val canvasWidthPx: Int,
    val canvasHeightPx: Int,
    val aspectRatio: Float,
    val zoom: Float,
    val panX: Float,
    val panY: Float,
    val activeTool: String,
    val brushColorHex: String,
    val brushSizeNorm: Float,
    val currentFrameIndex: Int,
    val frameCount: Int,
    val fps: Int,
    val activeLayerIndex: Int,
    val activeLayerName: String,
    val selectedElementCount: Int,
    val layerSummaries: List<String>,
    val symbolNames: List<String>,
    val sceneSummary: String = "",
    val guidesSummary: String = "",
    val cameraSummary: String = "",
    val directorSummary: String = "",
    val elementTagsSummary: String = "",
    val activeAnnotations: List<String> = emptyList(),
    val skeletonSummary: String = "",
    val clipSummary: String = "",
    val charactersSummary: String = "",
    val previousFrameSummary: String = "",
) {
    fun toPromptText(): String = buildString {
        appendLine("STUDIO_STATE:")
        appendLine("  project=\"$projectTitle\" size=${canvasWidthPx}x${canvasHeightPx} aspect=${"%.2f".format(aspectRatio)}")
        appendLine("  viewport=zoom:${"%.2f".format(zoom)}x pan:(${"%.2f".format(panX)},${"%.2f".format(panY)})")
        appendLine("  tool=$activeTool color=$brushColorHex brushSize=${"%.3f".format(brushSizeNorm)} selected=$selectedElementCount")
        appendLine("  frame=F${currentFrameIndex + 1}/$frameCount fps=$fps activeLayer=#$activeLayerIndex(\"$activeLayerName\")")
        if (previousFrameSummary.isNotBlank()) {
            appendLine("  PREVIOUS_FRAME_REFERENCE: $previousFrameSummary")
        }
        if (sceneSummary.isNotBlank()) appendLine("  scenes: $sceneSummary")
        if (guidesSummary.isNotBlank()) appendLine("  guides: $guidesSummary")
        if (cameraSummary.isNotBlank()) appendLine("  camera: $cameraSummary")
        if (directorSummary.isNotBlank()) appendLine("  director: $directorSummary")
        if (charactersSummary.isNotBlank()) appendLine("  CHARACTERS (preserve identity, palette & proportions): $charactersSummary")
        if (skeletonSummary.isNotBlank()) appendLine("  skeletons: $skeletonSummary")
        if (clipSummary.isNotBlank()) appendLine("  clips: $clipSummary")
        if (activeAnnotations.isNotEmpty()) {
            appendLine("  ACTIVE_PINNED_NOTES (respect these constraints; resolved notes excluded):")
            activeAnnotations.forEach { appendLine("    - $it") }
        }
        appendLine("  layers (${layerSummaries.size}):")
        layerSummaries.forEach { appendLine("    - $it") }
        if (elementTagsSummary.isNotBlank()) {
            appendLine("  frame_labels: $elementTagsSummary")
        }
        if (symbolNames.isNotEmpty()) {
            appendLine("  assets: ${symbolNames.take(20).joinToString(", ")}")
        }
        appendLine("  coords: normalized [0.0..1.0] where (0,0)=top-left, (1,1)=bottom-right, (0.5,0.5)=center")
    }.trim()
}

/**
 * Live canvas vision observer and structured studio-state inspector.
 * Uses WeAnimate's REAL `CanvasRenderer` so the AI literally sees what the user sees.
 */
object AiStudioInspector {

    private const val FULL_MAX_DIM = 960
    private const val REGION_MAX_DIM = 768

    fun buildStudioSnapshot(
        project: ProjectData,
        currentFrameIndex: Int,
        activeLayerIndex: Int,
        activeTool: DrawingTool,
        brushColorArgb: Long,
        brushSizeNorm: Float,
        selectedElementCount: Int,
        symbols: List<SymbolItem>,
        zoom: Float = 1f,
        panX: Float = 0f,
        panY: Float = 0f,
        activeLayerId: String? = null,
        layerEntries: Map<String, LayerRegistryEntry> = emptyMap(),
        aiAuthoredLayerIds: Set<String> = emptySet(),
        aiAuthoredElementIds: Set<String> = emptySet(),
    ): StudioStateSnapshot {
        val ratio = project.aspectRatio.coerceIn(0.45f, 2.25f)
        val w = if (ratio >= 1f) 1280 else (1280 * ratio).roundToInt().coerceAtLeast(540)
        val h = if (ratio >= 1f) (1280 / ratio).roundToInt().coerceAtLeast(540) else 1280
        val fi = currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
        val li = activeLayerIndex.coerceIn(0, (project.layers.size - 1).coerceAtLeast(0))
        val activeName = project.layers.getOrNull(li)?.name ?: "Layer 1"
        val bgHex = String.format("#%06X", 0xFFFFFF and brushColorArgb.toInt())
        val layerSummaries = project.layers.mapIndexed { idx, l ->
            val f = l.frames.getOrNull(fi)
            val strokeCount = f?.elements?.size ?: 0
            val populated = AnimationTaskManager.populatedFrameIndices(l)
            val populatedStr = if (populated.isEmpty()) "empty" else populated.sorted().joinToString(",") { "F${it + 1}" }
            val purpose = layerEntries[l.id]?.purpose?.takeIf { it.isNotBlank() } ?: AnimationTaskManager.inferPurpose(l.name)
            val elList = f?.elements.orEmpty()
            val humanElCount = elList.count { it.id !in aiAuthoredElementIds }
            val aiElCount = elList.count { it.id in aiAuthoredElementIds }
            val ownerTag = when {
                l.id in aiAuthoredLayerIds && humanElCount == 0 -> "owner=AI"
                aiElCount > 0 && humanElCount > 0 -> "owner=MIXED(human=$humanElCount,ai=$aiElCount)"
                else -> "owner=HUMAN"
            }
            val flags = buildList {
                if (!l.staticImagePath.isNullOrBlank() || !f?.backgroundImagePath.isNullOrBlank()) add("img")
                if (l.clipToLayerBelow) add("clip")
                if (l.alphaLock) add("alphaLock")
                if (l.isLocked) add("locked")
                if (!l.isVisible) add("hidden")
                if (!l.effects.isDefault || l.hasFxKeyframes) add("fx")
                if (l.rigConfig.enabled) add("rig")
                if (l.parallaxDepth != 1f) add("parallax=${"%.1f".format(l.parallaxDepth)}")
                if (l.hasTrimRange) add("trim=${l.effectiveTrimStart(project.frameCount) + 1}-${l.effectiveTrimEnd(project.frameCount) + 1}")
                if (l.parentLayerId != null) add("child")
            }.joinToString(",")
            "[$idx] \"${l.name}\" id=${l.id} role=$purpose $ownerTag (strokes=$strokeCount,frames=[$populatedStr/${project.frameCount}],op=${"%.2f".format(l.opacity)},${l.blendMode.name}${if (flags.isNotEmpty()) ",$flags" else ""})"
        }
        val prevSummary = AnimationTaskManager.computePreviousFrameSummary(
            project = project,
            layerId = activeLayerId ?: project.layers.getOrNull(li)?.id,
            currentFrameIndex = fi,
        )
        val activeLabels = project.layers.flatMap { l ->
            l.frames.getOrNull(fi)?.elements.orEmpty().mapNotNull { it.label?.takeIf(String::isNotBlank) }
        }.distinct().take(24)
        val sceneSummary = "active=#${project.activeSceneIndex + 1}/${project.totalSceneCount}(\"${project.activeSceneName}\") loop=${project.loopInFrame?.plus(1) ?: 1}-${project.loopOutFrame?.plus(1) ?: project.frameCount} markers=${project.sceneMarkers.size}"
        val guidesSummary = "guide=${project.guideConfig.mode.name} modelSheet=${project.modelSheetPreset.name} symmetry=${project.symmetryMode.name} onionSkin=${project.onionSkin.enabled}"
        val cameraSummary = if (project.cameraKeyframes.isEmpty()) "static" else project.cameraKeyframes.joinToString { "F${it.frameIndex + 1}:z${"%.1f".format(it.zoom)}" }
        val directorSummary = "overlay=${project.screenOverlay.mode.name} letterbox=${project.letterboxPreset.name} safeZone=${project.safeZoneMode.name} trackerTags=${project.trackerTags.joinToString { it.name }}"
        val activeAnnotations = project.annotations
            .filter { !it.isResolved && (it.frameIndex == null || it.frameIndex == fi) }
            .map { n ->
                val target = listOfNotNull(
                    n.targetLayerId?.let { lid -> project.layers.firstOrNull { it.id == lid }?.name?.let { "layer=\"$it\"" } },
                    n.targetElementId?.let { "el=${it.take(8)}" },
                ).joinToString(",")
                "\"${n.text}\" @ (${"%.2f".format(n.x)},${"%.2f".format(n.y)})${if (target.isNotEmpty()) " [$target]" else ""}"
            }
        val charactersSummary = project.characters.joinToString(" | ") { c ->
            val traits = (c.distinguishingFeatures + c.accessories).take(3).joinToString(",")
            val style = c.styleProfile.name
            val p = "skin=${c.skinPalette.baseHex},hair=${c.hairPalette.baseHex},eye=${c.eyePalette.baseHex},outfit=${c.outfitPalette.baseHex},accent=${c.accentPalette.baseHex}"
            val ratioTxt = "${"%.1f".format(c.proportions.headToBodyRatio)}hd"
            val viewsTxt = c.supportedViews.joinToString("/") { it.label }
            "${c.characterId}(\"${c.name}\",$style,$ratioTxt,$p${if (traits.isNotEmpty()) ",traits=[$traits]" else ""},views=$viewsTxt)"
        }
        val skeletonSummary = project.skeletons.joinToString { "${it.name}(${it.bones.size}b,${it.ikTargets.size}ik)" }
        val clipSummary = project.animationClips.joinToString { "${it.name}[${it.actionType.name}:F${it.startFrame + 1}-F${it.endFrame + 1}@${it.fps}fps]" }

        return StudioStateSnapshot(
            projectTitle = project.title,
            canvasWidthPx = w,
            canvasHeightPx = h,
            aspectRatio = ratio,
            zoom = zoom,
            panX = panX,
            panY = panY,
            activeTool = activeTool.name,
            brushColorHex = bgHex,
            brushSizeNorm = brushSizeNorm,
            currentFrameIndex = fi,
            frameCount = project.frameCount,
            fps = project.fps,
            activeLayerIndex = li,
            activeLayerName = activeName,
            selectedElementCount = selectedElementCount,
            layerSummaries = layerSummaries,
            symbolNames = symbols.map { it.name },
            sceneSummary = sceneSummary,
            guidesSummary = guidesSummary,
            cameraSummary = cameraSummary,
            directorSummary = directorSummary,
            elementTagsSummary = activeLabels.joinToString(", "),
            activeAnnotations = activeAnnotations,
            skeletonSummary = skeletonSummary,
            clipSummary = clipSummary,
            charactersSummary = charactersSummary,
            previousFrameSummary = prevSummary,
        )
    }

    /**
     * Renders an efficient inspection bitmap for the AI's live vision loop:
     * - `FULL_CANVAS`: whole composition capped at 512px max dimension.
     * - `ZOOM_REGION`: renders higher-res canvas, crops normalized [left..right, top..bottom], and scales to 448px.
     * - `SINGLE_LAYER`: isolates only the requested layer (over neutral subtle background) to inspect linework/colors cleanly.
     */
    fun renderInspectionBitmap(
        project: ProjectData,
        frameIndex: Int,
        request: ArtistInspectionRequest,
    ): Bitmap {
        val ratio = project.aspectRatio.coerceIn(0.45f, 2.25f)
        val fi = frameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))

        return when (request.mode) {
            ArtistViewportMode.SINGLE_LAYER -> {
                val targetName = request.layerName.trim()
                val isolatedProject = if (targetName.isNotEmpty()) {
                    val hasMatch = project.layers.any { it.name.equals(targetName, ignoreCase = true) }
                    if (hasMatch) {
                        project.copy(
                            layers = project.layers.map { l ->
                                l.copy(isVisible = l.name.equals(targetName, ignoreCase = true))
                            }
                        )
                    } else project
                } else project
                val (w, h) = computeDims(ratio, FULL_MAX_DIM)
                CanvasRenderer.renderProjectFrameToBitmap(
                    project = isolatedProject,
                    frameIndex = fi,
                    width = w,
                    height = h,
                    includeOnionSkin = false,
                    includeGrid = false,
                    applyCamera = request.applyCamera,
                )
            }
            ArtistViewportMode.SILHOUETTE -> {
                val (w, h) = computeDims(ratio, FULL_MAX_DIM)
                val base = CanvasRenderer.renderProjectFrameToBitmap(
                    project = project.copy(backgroundColorArgb = 0xFFFFFFFFL),
                    frameIndex = fi,
                    width = w,
                    height = h,
                    includeOnionSkin = false,
                    includeGrid = false,
                    applyCamera = request.applyCamera,
                )
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val px = IntArray(w * h)
                base.getPixels(px, 0, w, 0, 0, w, h)
                for (i in px.indices) {
                    val c = px[i]
                    val lum = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
                    px[i] = if (lum < 238) Color.BLACK else Color.WHITE
                }
                out.setPixels(px, 0, w, 0, 0, w, h)
                base.recycle()
                out
            }
            ArtistViewportMode.LINE_ART -> {
                val (w, h) = computeDims(ratio, FULL_MAX_DIM)
                val lineLayers = project.layers.map { layer ->
                    val skipLayer = layer.name.contains("bg", ignoreCase = true) ||
                        layer.name.contains("background", ignoreCase = true) ||
                        layer.name.contains("shade", ignoreCase = true) ||
                        layer.name.contains("shadow", ignoreCase = true) ||
                        layer.name.contains("highlight", ignoreCase = true) ||
                        layer.name.contains("fx", ignoreCase = true) ||
                        layer.name.contains("glow", ignoreCase = true) ||
                        layer.name.contains("guide", ignoreCase = true)
                    layer.copy(
                        isVisible = layer.isVisible && !skipLayer,
                        frames = layer.frames.mapIndexed { idx, frame ->
                            if (idx != fi) frame else frame.copy(
                                elements = frame.elements.filter { el ->
                                    !el.shapeFilled &&
                                        el.fillColorArgb == null &&
                                        el.poseRole != com.example.data.model.AnimeConstructionGuideEngine.GUIDE_ROLE
                                }
                            )
                        },
                    )
                }
                CanvasRenderer.renderProjectFrameToBitmap(
                    project = project.copy(backgroundColorArgb = 0xFFFFFFFFL, layers = lineLayers),
                    frameIndex = fi,
                    width = w,
                    height = h,
                    includeOnionSkin = false,
                    includeGrid = false,
                    applyCamera = request.applyCamera,
                )
            }
            ArtistViewportMode.COLOR_PASS -> {
                val (w, h) = computeDims(ratio, FULL_MAX_DIM)
                val colorLayers = project.layers.map { layer ->
                    val isGuideOrLine = layer.name.contains("line", ignoreCase = true) ||
                        layer.name.contains("ink", ignoreCase = true) ||
                        layer.name.contains("sketch", ignoreCase = true) ||
                        layer.name.contains("guide", ignoreCase = true)
                    layer.copy(
                        isVisible = layer.isVisible && !isGuideOrLine,
                        frames = layer.frames.mapIndexed { idx, frame ->
                            if (idx != fi) frame else frame.copy(
                                elements = frame.elements.filter { el ->
                                    (el.shapeFilled || el.fillColorArgb != null || el.strokeWidthNorm >= 0.01f) &&
                                        el.poseRole != com.example.data.model.AnimeConstructionGuideEngine.GUIDE_ROLE
                                }
                            )
                        },
                    )
                }
                CanvasRenderer.renderProjectFrameToBitmap(
                    project = project.copy(layers = colorLayers),
                    frameIndex = fi,
                    width = w,
                    height = h,
                    includeOnionSkin = false,
                    includeGrid = false,
                    applyCamera = request.applyCamera,
                )
            }
            ArtistViewportMode.CHARACTER_ONLY -> {
                val (w, h) = computeDims(ratio, FULL_MAX_DIM)
                val targetCharId = request.layerName.trim().takeIf { it.isNotBlank() }
                val hasSemanticChars = project.layers.any { l ->
                    l.frames.getOrNull(fi)?.elements?.any { !it.characterId.isNullOrBlank() } == true
                }
                val charLayers = project.layers.map { layer ->
                    val isCharLayer = layer.name.contains("char", ignoreCase = true) ||
                        layer.name.contains("hero", ignoreCase = true) ||
                        layer.name.contains("fighter", ignoreCase = true) ||
                        layer.name.contains("warrior", ignoreCase = true) ||
                        layer.name.contains("line", ignoreCase = true)
                    val filteredFrames = layer.frames.mapIndexed { idx, frame ->
                        if (idx != fi) frame else frame.copy(
                            elements = frame.elements.filter { el ->
                                if (el.poseRole == com.example.data.model.AnimeConstructionGuideEngine.GUIDE_ROLE) return@filter false
                                if (hasSemanticChars) {
                                    if (targetCharId != null && project.characters.any { it.characterId.equals(targetCharId, true) }) {
                                        el.characterId.equals(targetCharId, ignoreCase = true)
                                    } else {
                                        !el.characterId.isNullOrBlank()
                                    }
                                } else {
                                    isCharLayer
                                }
                            }
                        )
                    }
                    layer.copy(
                        isVisible = layer.isVisible && (hasSemanticChars || isCharLayer),
                        frames = filteredFrames,
                    )
                }
                CanvasRenderer.renderProjectFrameToBitmap(
                    project = project.copy(backgroundColorArgb = 0xFFF2F4F8L, layers = charLayers),
                    frameIndex = fi,
                    width = w,
                    height = h,
                    includeOnionSkin = false,
                    includeGrid = false,
                    applyCamera = request.applyCamera,
                )
            }
            ArtistViewportMode.MOTION_PATH -> {
                val (w, h) = computeDims(ratio, FULL_MAX_DIM)
                val bmp = CanvasRenderer.renderProjectFrameToBitmap(
                    project = project,
                    frameIndex = fi,
                    width = w,
                    height = h,
                    includeOnionSkin = false,
                    includeGrid = false,
                    applyCamera = request.applyCamera,
                )
                val c = android.graphics.Canvas(bmp)
                CanvasRenderer.drawMotionArcsOverlay(c, project, 0, fi, w.toFloat(), h.toFloat())
                bmp
            }
            ArtistViewportMode.CONTACT_SHEET -> {
                val total = project.frameCount.coerceAtLeast(1)
                val sampleCount = min(4, total)
                val indices = List(sampleCount) { i ->
                    if (sampleCount == 1) 0 else (i * (total - 1)) / (sampleCount - 1)
                }
                val cellW = 240
                val cellH = (240 / ratio).roundToInt().coerceIn(140, 280)
                val sheet = Bitmap.createBitmap(cellW * 2, cellH * 2, Bitmap.Config.ARGB_8888)
                val c = android.graphics.Canvas(sheet)
                c.drawColor(Color.parseColor("#11131A"))
                indices.forEachIndexed { slot, fIdx ->
                    val cell = CanvasRenderer.renderProjectFrameToBitmap(
                        project = project,
                        frameIndex = fIdx,
                        width = cellW - 8,
                        height = cellH - 8,
                        includeOnionSkin = false,
                        includeGrid = false,
                        applyCamera = request.applyCamera,
                    )
                    val col = slot % 2
                    val row = slot / 2
                    c.drawBitmap(cell, (col * cellW + 4).toFloat(), (row * cellH + 4).toFloat(), null)
                    cell.recycle()
                }
                sheet
            }
            ArtistViewportMode.LOOP_SEAM -> {
                val cellW = 256
                val cellH = (256 / ratio).roundToInt().coerceIn(160, 320)
                val seam = Bitmap.createBitmap(cellW * 2, cellH, Bitmap.Config.ARGB_8888)
                val c = android.graphics.Canvas(seam)
                val first = CanvasRenderer.renderProjectFrameToBitmap(
                    project = project, frameIndex = 0, width = cellW - 4, height = cellH,
                    includeOnionSkin = false, includeGrid = false, applyCamera = request.applyCamera,
                )
                val last = CanvasRenderer.renderProjectFrameToBitmap(
                    project = project, frameIndex = (project.frameCount - 1).coerceAtLeast(0), width = cellW - 4, height = cellH,
                    includeOnionSkin = false, includeGrid = false, applyCamera = request.applyCamera,
                )
                c.drawBitmap(first, 0f, 0f, null)
                c.drawBitmap(last, (cellW + 4).toFloat(), 0f, null)
                val divider = android.graphics.Paint().apply { color = Color.parseColor("#FF1F71"); strokeWidth = 4f }
                c.drawLine(cellW.toFloat(), 0f, cellW.toFloat(), cellH.toFloat(), divider)
                first.recycle()
                last.recycle()
                seam
            }
            ArtistViewportMode.ZOOM_REGION -> {
                val l = request.left.coerceIn(0f, 0.9f)
                val t = request.top.coerceIn(0f, 0.9f)
                val r = request.right.coerceIn(l + 0.08f, 1f)
                val b = request.bottom.coerceIn(t + 0.08f, 1f)
                val (fullW, fullH) = computeDims(ratio, 960)
                val full = CanvasRenderer.renderProjectFrameToBitmap(
                    project = project,
                    frameIndex = fi,
                    width = fullW,
                    height = fullH,
                    includeOnionSkin = false,
                    includeGrid = false,
                    applyCamera = request.applyCamera,
                )
                try {
                    val leftPx = (l * fullW).roundToInt().coerceIn(0, fullW - 8)
                    val topPx = (t * fullH).roundToInt().coerceIn(0, fullH - 8)
                    val rightPx = (r * fullW).roundToInt().coerceIn(leftPx + 8, fullW)
                    val bottomPx = (b * fullH).roundToInt().coerceIn(topPx + 8, fullH)
                    val crop = Bitmap.createBitmap(full, leftPx, topPx, rightPx - leftPx, bottomPx - topPx)
                    val cropRatio = crop.width.toFloat() / crop.height.coerceAtLeast(1).toFloat()
                    val (outW, outH) = computeDims(cropRatio, REGION_MAX_DIM)
                    val scaled = Bitmap.createScaledBitmap(crop, outW, outH, true)
                    if (crop !== scaled) crop.recycle()
                    scaled
                } finally {
                    full.recycle()
                }
            }
            ArtistViewportMode.ONION_SKIN -> {
                val (w, h) = computeDims(ratio, FULL_MAX_DIM)
                val targetName = request.layerName.trim()
                val prevIdx = (fi - 1).coerceAtLeast(0)
                val targetOnionIdx = when {
                    targetName.isNotEmpty() -> project.layers.indexOfFirst {
                        it.id == targetName || it.name.equals(targetName, ignoreCase = true)
                    }.takeIf { it >= 0 }
                    else -> null
                    // Do NOT fall back to an unrelated layer: presenting another
                    // layer's onion skin as "previous-frame continuity" makes the model
                    // believe the wrong thing moved. With no explicit target we render the
                    // whole composition with onion skin enabled instead.
                } ?: -1
                val onionProject = project.copy(
                    onionSkin = project.onionSkin.copy(
                        enabled = true,
                        prevFrames = project.onionSkin.prevFrames.coerceAtLeast(2),
                        nextFrames = project.onionSkin.nextFrames.coerceAtLeast(1),
                        opacity = project.onionSkin.opacity.coerceAtLeast(0.45f),
                        drawOnTop = false,
                    )
                )
                CanvasRenderer.renderProjectFrameToBitmap(
                    project = onionProject,
                    frameIndex = fi,
                    width = w,
                    height = h,
                    includeOnionSkin = true,
                    includeGrid = false,
                    activeLayerIndex = targetOnionIdx,
                    applyCamera = request.applyCamera,
                )
            }
            ArtistViewportMode.FULL_CANVAS -> {
                val (w, h) = computeDims(ratio, FULL_MAX_DIM)
                CanvasRenderer.renderProjectFrameToBitmap(
                    project = project,
                    frameIndex = fi,
                    width = w,
                    height = h,
                    includeOnionSkin = false,
                    includeGrid = false,
                    applyCamera = request.applyCamera,
                )
            }
        }
    }

    /**
     * Saves a compact PNG preview of what the AI just saw so the user can inspect it in the activity panel.
     */
    fun saveVisionPreview(bitmap: Bitmap, dir: File): String {
        dir.mkdirs()
        val file = File(dir, "latest_ai_vision.png")
        FileOutputStream(file).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 85, fos)
        }
        return file.absolutePath
    }

    /**
     * Fast 16x16 sampled perceptual difference ratio [0f..1f] between two canvas snapshots.
     * Used both to verify that drawing operations actually rendered pixels AND to avoid
     * wasting vision-model calls when nothing changed.
     */
    fun computeChangeRatio(before: Bitmap?, after: Bitmap?, grid: Int = 24): Float {
        if (before == null || after == null) return 1f
        val g = grid.coerceIn(8, 64)
        var changed = 0
        val total = g * g
        for (gy in 0 until g) {
            val fy = (gy + 0.5f) / g
            val by = (fy * (before.height - 1)).roundToInt().coerceIn(0, before.height - 1)
            val ay = (fy * (after.height - 1)).roundToInt().coerceIn(0, after.height - 1)
            for (gx in 0 until g) {
                val fx = (gx + 0.5f) / g
                val bx = (fx * (before.width - 1)).roundToInt().coerceIn(0, before.width - 1)
                val ax = (fx * (after.width - 1)).roundToInt().coerceIn(0, after.width - 1)
                val p1 = before.getPixel(bx, by)
                val p2 = after.getPixel(ax, ay)
                val diff = abs(Color.red(p1) - Color.red(p2)) +
                    abs(Color.green(p1) - Color.green(p2)) +
                    abs(Color.blue(p1) - Color.blue(p2)) +
                    abs(Color.alpha(p1) - Color.alpha(p2))
                if (diff > 18) changed++
            }
        }
        return changed.toFloat() / total.toFloat()
    }

    /**
     * Returns a **disposable copy** of [source] stamped with a subtle, contrast-safe normalized
     * [0.0..1.0] 10x10 coordinate ruler (`0.2`, `0.4`, `0.6`, `0.8` edge ticks and faint hairlines).
     *
     * Used exclusively on bitmaps sent to vision models so they can anchor strokes, eyes, props,
     * and ground contacts to accurate coordinates without guessing blind. Never mutates [source]
     * and is never rendered into the user canvas, preview thumbnails, or exported videos.
     */
    fun drawVisionCoordinateRuler(
        source: Bitmap,
        showProportionGuide: Boolean = false,
        headUnits: Float = 5.5f,
        showSpatialCells: Boolean = false,
        spatialResolution: SpatialGridResolution = SpatialGridResolution.MEDIUM,
    ): Bitmap {
        val copy = source.copy(Bitmap.Config.ARGB_8888, true) ?: return source
        val w = copy.width.toFloat()
        val h = copy.height.toFloat()
        if (w < 64f || h < 64f) return copy

        val canvas = Canvas(copy)
        val darkLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(42, 0, 0, 0)
            strokeWidth = 1f
            style = Paint.Style.STROKE
        }
        val lightLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(38, 255, 255, 255)
            strokeWidth = 1f
            style = Paint.Style.STROKE
        }
        val centerDarkLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(66, 0, 0, 0)
            strokeWidth = 1.2f
            style = Paint.Style.STROKE
        }
        val centerLightLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(58, 255, 255, 255)
            strokeWidth = 1.2f
            style = Paint.Style.STROKE
        }

        // Subtle dual-tone hairlines every 0.1 so marks stay visible on both dark and bright art.
        for (i in 1..9) {
            val frac = i / 10f
            val isCenter = i == 5
            val dPaint = if (isCenter) centerDarkLine else darkLine
            val lPaint = if (isCenter) centerLightLine else lightLine
            val x = (frac * w).roundToInt().toFloat()
            val y = (frac * h).roundToInt().toFloat()
            canvas.drawLine(x, 0f, x, h, dPaint)
            canvas.drawLine(x + 1f, 0f, x + 1f, h, lPaint)
            canvas.drawLine(0f, y, w, y, dPaint)
            canvas.drawLine(0f, y + 1f, w, y + 1f, lPaint)
        }

        val labelSize = (min(w, h) * 0.024f).coerceIn(10f, 15f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(148, 12, 14, 22)
            style = Paint.Style.FILL
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 240, 246, 255)
            textSize = labelSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 255, 255, 255)
            strokeWidth = 1.5f
        }
        val padH = 3f
        val padV = 2f
        val fm = textPaint.fontMetrics
        val textH = fm.descent - fm.ascent

        val majorSteps = floatArrayOf(0.2f, 0.4f, 0.6f, 0.8f)
        for (v in majorSteps) {
            val lbl = "%.1f".format(v)
            val tw = textPaint.measureText(lbl)

            // Top edge X coordinate label
            val x = v * w
            canvas.drawLine(x, 0f, x, 6f, tickPaint)
            val topLeft = (x - tw / 2f - padH).coerceIn(2f, (w - tw - padH * 2f - 2f).coerceAtLeast(2f))
            canvas.drawRoundRect(
                topLeft,
                2f,
                topLeft + tw + padH * 2f,
                2f + textH + padV,
                3f,
                3f,
                bgPaint,
            )
            canvas.drawText(lbl, topLeft + padH, 2f - fm.ascent, textPaint)

            // Left edge Y coordinate label
            val y = v * h
            canvas.drawLine(0f, y, 6f, y, tickPaint)
            val boxTop = (y - textH / 2f - padV / 2f).coerceIn(2f, (h - textH - padV - 2f).coerceAtLeast(2f))
            canvas.drawRoundRect(
                2f,
                boxTop,
                2f + tw + padH * 2f,
                boxTop + textH + padV,
                3f,
                3f,
                bgPaint,
            )
            canvas.drawText(lbl, 2f + padH, boxTop - fm.ascent, textPaint)
        }

        // Optional anime character proportion & symmetry guide (right-edge head units + x=0.50 axis)
        if (showProportionGuide) {
            val safeHeads = headUnits.takeIf { it.isFinite() }?.coerceIn(2.5f, 9f) ?: 5.5f
            val symPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(120, 56, 189, 248) // subtle cyan centerline
                strokeWidth = 1.4f
                style = Paint.Style.STROKE
                pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f, 5f), 0f)
            }
            val cx = w * 0.5f
            canvas.drawLine(cx, 0f, cx, h, symPaint)

            val propPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(95, 250, 204, 21) // soft amber head-ratio tick
                strokeWidth = 1.1f
            }
            val propTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(235, 254, 240, 138)
                textSize = (labelSize * 0.88f).coerceIn(9f, 13f)
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val propFm = propTextPaint.fontMetrics
            val propH = propFm.descent - propFm.ascent
            val topY = h * 0.12f
            val botY = h * 0.88f
            val span = botY - topY
            val totalTicks = kotlin.math.floor(safeHeads.toDouble()).toInt().coerceAtLeast(2)
            for (u in 0..totalTicks) {
                val fy = topY + span * (u.toFloat() / safeHeads)
                if (fy > h - 4f) break
                canvas.drawLine(w - 28f, fy, w - 2f, fy, propPaint)
                val tag = "${u}H"
                val tw = propTextPaint.measureText(tag)
                val bx = (w - tw - padH * 2f - 4f).coerceAtLeast(2f)
                val by = (fy - propH / 2f).coerceIn(2f, (h - propH - padV - 2f).coerceAtLeast(2f))
                canvas.drawRoundRect(bx, by, bx + tw + padH * 2f, by + propH + padV, 3f, 3f, bgPaint)
                canvas.drawText(tag, bx + padH, by - propFm.ascent, propTextPaint)
            }
        }
        // Optional subtle numbered spatial grid cells (AI-only overlay) matching `regionCells` IDs.
        if (showSpatialCells) {
            val gridSpec = SpatialGridEngine.specFor(spatialResolution, copy.width, copy.height)
            val cellW = w / gridSpec.cols.toFloat()
            val cellH = h / gridSpec.rows.toFloat()
            val minCell = min(cellW, cellH)
            val step = when {
                gridSpec.cols <= 10 -> 1
                minCell >= 34f -> 1
                minCell >= 20f -> 2
                else -> 4
            }
            val cellLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(46, 56, 189, 248)
                strokeWidth = 0.85f
                style = Paint.Style.STROKE
            }
            if (spatialResolution != SpatialGridResolution.MEDIUM) {
                for (c in 1 until gridSpec.cols) {
                    val gx = c * cellW
                    canvas.drawLine(gx, 0f, gx, h, cellLinePaint)
                }
                for (r in 1 until gridSpec.rows) {
                    val gy = r * cellH
                    canvas.drawLine(0f, gy, w, gy, cellLinePaint)
                }
            }
            val cellFont = (minCell * if (step == 1) 0.25f else 0.40f).coerceIn(8.5f, 13f)
            val cellTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(175, 226, 232, 240)
                textSize = cellFont
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            }
            val cellBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(86, 15, 23, 42)
                style = Paint.Style.FILL
            }
            val cfm = cellTextPaint.fontMetrics
            val ch = cfm.descent - cfm.ascent
            for (r in 0 until gridSpec.rows step step) {
                for (c in 0 until gridSpec.cols step step) {
                    // Keep top & left margin clear of edge ruler labels
                    if (r == 0 && c == 0) continue
                    val id = r * gridSpec.cols + c + 1
                    val tag = gridSpec.formatCellId(id)
                    val tw = cellTextPaint.measureText(tag)
                    val bx = c * cellW + 2f
                    val by = r * cellH + 2f
                    canvas.drawRoundRect(bx, by, bx + tw + 4f, by + ch + 1f, 2f, 2f, cellBgPaint)
                    canvas.drawText(tag, bx + 2f, by - cfm.ascent, cellTextPaint)
                }
            }
        }
        return copy
    }

    private fun computeDims(ratio: Float, maxDim: Int): Pair<Int, Int> {
        val safe = ratio.coerceIn(0.35f, 3.0f)
        return if (safe >= 1f) {
            maxDim to max(64, (maxDim / safe).roundToInt())
        } else {
            max(64, (maxDim * safe).roundToInt()) to maxDim
        }
    }
}
