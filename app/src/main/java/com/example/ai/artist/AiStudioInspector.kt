package com.example.ai.artist

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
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
) {
    fun toPromptText(): String = buildString {
        appendLine("STUDIO_STATE:")
        appendLine("  project=\"$projectTitle\" size=${canvasWidthPx}x${canvasHeightPx} aspect=${"%.2f".format(aspectRatio)}")
        appendLine("  viewport=zoom:${"%.2f".format(zoom)}x pan:(${"%.2f".format(panX)},${"%.2f".format(panY)})")
        appendLine("  tool=$activeTool color=$brushColorHex brushSize=${"%.3f".format(brushSizeNorm)} selected=$selectedElementCount")
        appendLine("  frame=F${currentFrameIndex + 1}/$frameCount fps=$fps activeLayer=#$activeLayerIndex(\"$activeLayerName\")")
        if (sceneSummary.isNotBlank()) appendLine("  scenes: $sceneSummary")
        if (guidesSummary.isNotBlank()) appendLine("  guides: $guidesSummary")
        if (cameraSummary.isNotBlank()) appendLine("  camera: $cameraSummary")
        if (directorSummary.isNotBlank()) appendLine("  director: $directorSummary")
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

    private const val FULL_MAX_DIM = 512
    private const val REGION_MAX_DIM = 448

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
            "[$idx] \"${l.name}\" (strokes=$strokeCount,op=${"%.2f".format(l.opacity)},${l.blendMode.name}${if (flags.isNotEmpty()) ",$flags" else ""})"
        }
        val activeLabels = project.layers.flatMap { l ->
            l.frames.getOrNull(fi)?.elements.orEmpty().mapNotNull { it.label?.takeIf(String::isNotBlank) }
        }.distinct().take(24)
        val sceneSummary = "active=#${project.activeSceneIndex + 1}/${project.totalSceneCount}(\"${project.activeSceneName}\") loop=${project.loopInFrame?.plus(1) ?: 1}-${project.loopOutFrame?.plus(1) ?: project.frameCount} markers=${project.sceneMarkers.size}"
        val guidesSummary = "guide=${project.guideConfig.mode.name} modelSheet=${project.modelSheetPreset.name} symmetry=${project.symmetryMode.name} onionSkin=${project.onionSkin.enabled}"
        val cameraSummary = if (project.cameraKeyframes.isEmpty()) "static" else project.cameraKeyframes.joinToString { "F${it.frameIndex + 1}:z${"%.1f".format(it.zoom)}" }
        val directorSummary = "overlay=${project.screenOverlay.mode.name} letterbox=${project.letterboxPreset.name} safeZone=${project.safeZoneMode.name} trackerTags=${project.trackerTags.joinToString { it.name }}"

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
                    applyCamera = false,
                )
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
                    applyCamera = false,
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
            ArtistViewportMode.FULL_CANVAS -> {
                val (w, h) = computeDims(ratio, FULL_MAX_DIM)
                CanvasRenderer.renderProjectFrameToBitmap(
                    project = project,
                    frameIndex = fi,
                    width = w,
                    height = h,
                    includeOnionSkin = false,
                    includeGrid = false,
                    applyCamera = false,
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

    private fun computeDims(ratio: Float, maxDim: Int): Pair<Int, Int> {
        val safe = ratio.coerceIn(0.35f, 3.0f)
        return if (safe >= 1f) {
            maxDim to max(64, (maxDim / safe).roundToInt())
        } else {
            max(64, (maxDim * safe).roundToInt()) to maxDim
        }
    }
}
