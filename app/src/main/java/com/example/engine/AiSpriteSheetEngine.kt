package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.example.ai.SpriteGridSpec
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.SymbolItem
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class SlicedSpriteFrameResult(
    val framePaths: List<String>,
    val previewBitmaps: List<Bitmap>,
    val cols: Int,
    val rows: Int,
    val transparentBg: Boolean,
)

/**
 * Pure-Kotlin + Android Bitmap sprite-sheet slicer and cutout cleaner for AI-generated
 * animation clips and transparent assets.
 */
object AiSpriteSheetEngine {

    /**
     * Slices a grid sprite sheet into individual cell bitmaps in reading order
     * (left-to-right, top-to-bottom). Applies a small inner gutter trim to avoid
     * edge bleeding between neighboring cells.
     */
    fun sliceGrid(
        sheet: Bitmap,
        grid: SpriteGridSpec,
        gutterTrimRatio: Float = 0.015f,
    ): List<Bitmap> {
        val cols = grid.cols.coerceAtLeast(1)
        val rows = grid.rows.coerceAtLeast(1)
        val cellW = (sheet.width / cols).coerceAtLeast(1)
        val cellH = (sheet.height / rows).coerceAtLeast(1)
        val trimX = (cellW * gutterTrimRatio.coerceIn(0f, 0.1f)).roundToInt()
        val trimY = (cellH * gutterTrimRatio.coerceIn(0f, 0.1f)).roundToInt()
        val out = ArrayList<Bitmap>(cols * rows)

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val left = (c * cellW + trimX).coerceIn(0, (sheet.width - 1).coerceAtLeast(0))
                val top = (r * cellH + trimY).coerceIn(0, (sheet.height - 1).coerceAtLeast(0))
                val right = (((c + 1) * cellW) - trimX).coerceIn(left + 1, sheet.width)
                val bottom = (((r + 1) * cellH) - trimY).coerceIn(top + 1, sheet.height)
                out.add(Bitmap.createBitmap(sheet, left, top, (right - left).coerceAtLeast(1), (bottom - top).coerceAtLeast(1)))
            }
        }
        return out
    }

    /**
     * Removes a uniform outer background (e.g. solid white or chroma backdrop) using a
     * border-sampled BFS flood-fill so interior whites/highlights (eyes, teeth, speculars)
     * remain completely untouched. Applies soft edge feathering for crisp anti-aliased cutouts.
     */
    fun removeUniformBorderBackground(
        src: Bitmap,
        tolerance: Float = 44f,
        feather: Float = 20f,
    ): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= 2 || h <= 2) return src.copy(Bitmap.Config.ARGB_8888, true)

        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        // Sample border pixels (4 corners + evenly spaced outer edges) to compute median-ish BG RGB.
        val sampleR = ArrayList<Int>()
        val sampleG = ArrayList<Int>()
        val sampleB = ArrayList<Int>()
        val stepX = max(1, w / 24)
        val stepY = max(1, h / 24)
        for (x in 0 until w step stepX) {
            val topPx = pixels[x]
            val botPx = pixels[(h - 1) * w + x]
            sampleR.add(Color.red(topPx)); sampleG.add(Color.green(topPx)); sampleB.add(Color.blue(topPx))
            sampleR.add(Color.red(botPx)); sampleG.add(Color.green(botPx)); sampleB.add(Color.blue(botPx))
        }
        for (y in 0 until h step stepY) {
            val leftPx = pixels[y * w]
            val rightPx = pixels[y * w + (w - 1)]
            sampleR.add(Color.red(leftPx)); sampleG.add(Color.green(leftPx)); sampleB.add(Color.blue(leftPx))
            sampleR.add(Color.red(rightPx)); sampleG.add(Color.green(rightPx)); sampleB.add(Color.blue(rightPx))
        }
        val bgR = sampleR.sorted()[sampleR.size / 2]
        val bgG = sampleG.sorted()[sampleG.size / 2]
        val bgB = sampleB.sorted()[sampleB.size / 2]

        val hardCut = tolerance.coerceAtLeast(8f)
        val softCut = hardCut + feather.coerceAtLeast(0f)

        fun distToBg(argb: Int): Float {
            val dr = Color.red(argb) - bgR
            val dg = Color.green(argb) - bgG
            val db = Color.blue(argb) - bgB
            return sqrt((dr * dr + dg * dg + db * db).toFloat())
        }

        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        fun enqueueIfBg(x: Int, y: Int) {
            val idx = y * w + x
            if (visited[idx]) return
            val px = pixels[idx]
            if (Color.alpha(px) == 0 || distToBg(px) <= softCut) {
                visited[idx] = true
                queue[tail++] = idx
            }
        }

        for (x in 0 until w) {
            enqueueIfBg(x, 0)
            enqueueIfBg(x, h - 1)
        }
        for (y in 0 until h) {
            enqueueIfBg(0, y)
            enqueueIfBg(w - 1, y)
        }

        while (head < tail) {
            val idx = queue[head++]
            val x = idx % w
            val y = idx / w
            val px = pixels[idx]
            val d = distToBg(px)
            if (d <= hardCut || Color.alpha(px) == 0) {
                pixels[idx] = 0x00000000
            } else {
                val alphaRatio = ((d - hardCut) / (softCut - hardCut).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val nextA = (Color.alpha(px) * alphaRatio).roundToInt().coerceIn(0, 255)
                pixels[idx] = Color.argb(nextA, Color.red(px), Color.green(px), Color.blue(px))
            }

            if (d <= hardCut + feather * 0.45f) {
                if (x > 0) enqueueIfBg(x - 1, y)
                if (x + 1 < w) enqueueIfBg(x + 1, y)
                if (y > 0) enqueueIfBg(x, y - 1)
                if (y + 1 < h) enqueueIfBg(x, y + 1)
            }
        }

        // Remove tiny isolated edge-spill dots left behind? Keep fast & clean for production speed.
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Finds the tight non-transparent bounding box of a bitmap, returning null if completely blank.
     */
    fun findAlphaBounds(bmp: Bitmap, alphaThreshold: Int = 20): Rect? {
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return null
        val row = IntArray(w)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            bmp.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                if (Color.alpha(row[x]) > alphaThreshold) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        return if (maxX >= minX && maxY >= minY) Rect(minX, minY, maxX + 1, maxY + 1) else null
    }

    /**
     * Re-centers the visible cutout content inside a uniform square/rectangular canvas so
     * sequential animation frames play smoothly with zero grid-alignment jitter.
     */
    fun autoCenterFrame(
        src: Bitmap,
        targetWidth: Int = src.width,
        targetHeight: Int = src.height,
        padRatio: Float = 0.08f,
        alphaThreshold: Int = 20,
    ): Bitmap {
        val bounds = findAlphaBounds(src, alphaThreshold) ?: return src.copy(Bitmap.Config.ARGB_8888, true)
        val out = Bitmap.createBitmap(targetWidth.coerceAtLeast(1), targetHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val availW = out.width * (1f - padRatio.coerceIn(0f, 0.35f) * 2f)
        val availH = out.height * (1f - padRatio.coerceIn(0f, 0.35f) * 2f)
        val bw = bounds.width().coerceAtLeast(1).toFloat()
        val bh = bounds.height().coerceAtLeast(1).toFloat()
        val scale = min(availW / bw, availH / bh)
        val drawW = bw * scale
        val drawH = bh * scale
        val left = (out.width - drawW) / 2f
        val top = (out.height - drawH) / 2f
        val dst = Rect(left.roundToInt(), top.roundToInt(), (left + drawW).roundToInt(), (top + drawH).roundToInt())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, bounds, dst, paint)
        return out
    }

    /**
     * Full cutout processing for a single AI asset bitmap: runs border flood-fill cleanly,
     * optionally falls back to `SmartBgRemovalEngine` when border removal leaves >92% solid,
     * and centers the cutout nicely.
     */
    suspend fun extractCleanCutoutAsset(
        src: Bitmap,
        tryMlKitIfNeeded: Boolean = false,
    ): Bitmap {
        val fastCutout = removeUniformBorderBackground(src, tolerance = 46f, feather = 22f)
        val bounds = findAlphaBounds(fastCutout, alphaThreshold = 20)
        val areaRatio = if (bounds != null) {
            (bounds.width().toFloat() * bounds.height().toFloat()) / (src.width.coerceAtLeast(1) * src.height.coerceAtLeast(1)).toFloat()
        } else 0f

        val bestCutout = if (tryMlKitIfNeeded && (bounds == null || areaRatio > 0.94f)) {
            val smart = runCatching {
                SmartBgRemovalEngine.smartAutoRemoveBackground(src, tryMlKit = true)
            }.getOrNull()
            if (smart != null) {
                if (fastCutout !== src) fastCutout.recycle()
                smart.bitmap
            } else {
                fastCutout
            }
        } else {
            fastCutout
        }

        val centered = autoCenterFrame(bestCutout, src.width, src.height, padRatio = 0.06f)
        if (bestCutout !== src && bestCutout !== centered) bestCutout.recycle()
        return centered
    }

    /**
     * Slices a generated sprite sheet, optionally strips uniform backgrounds & auto-centers
     * each cell, saves individual PNG frame files under [outputDir], and returns file paths
     * plus compact thumbnail previews ready for in-dialog playback.
     */
    fun processAndSaveSpriteSheet(
        sheet: Bitmap,
        grid: SpriteGridSpec,
        outputDir: File,
        removeBg: Boolean = true,
        autoCenter: Boolean = true,
        prefix: String = "ai_clip",
    ): SlicedSpriteFrameResult {
        outputDir.mkdirs()
        val rawCells = sliceGrid(sheet, grid)
        val targetW = rawCells.firstOrNull()?.width?.coerceIn(128, 768) ?: 512
        val targetH = rawCells.firstOrNull()?.height?.coerceIn(128, 768) ?: 512
        val paths = mutableListOf<String>()
        val previews = mutableListOf<Bitmap>()
        val stamp = "${System.currentTimeMillis()}_${abs(UUID.randomUUID().hashCode()) % 10_000}"

        try {
            // Compute shared scale factor across cells when auto-centering so breathing/jump keeps real proportions.
            rawCells.forEachIndexed { idx, cell ->
                var processed = cell
                try {
                    if (removeBg) {
                        processed = removeUniformBorderBackground(cell, tolerance = 46f, feather = 20f)
                    }
                    if (autoCenter && removeBg) {
                        val centered = autoCenterFrame(processed, targetW, targetH, padRatio = 0.07f)
                        if (processed !== cell) processed.recycle()
                        processed = centered
                    }
                    val file = File(outputDir, "${prefix}_${stamp}_f${idx + 1}.png")
                    FileOutputStream(file).use { fos ->
                        processed.compress(Bitmap.CompressFormat.PNG, 95, fos)
                    }
                    paths.add(file.absolutePath)

                    val maxPrev = 320
                    val scale = min(1f, min(maxPrev.toFloat() / processed.width.coerceAtLeast(1), maxPrev.toFloat() / processed.height.coerceAtLeast(1)))
                    val pw = (processed.width * scale).roundToInt().coerceAtLeast(1)
                    val ph = (processed.height * scale).roundToInt().coerceAtLeast(1)
                    previews.add(Bitmap.createScaledBitmap(processed, pw, ph, true))
                } finally {
                    if (processed !== cell && !processed.isRecycled) processed.recycle()
                    if (!cell.isRecycled) cell.recycle()
                }
            }
        } catch (e: Exception) {
            previews.forEach { if (!it.isRecycled) it.recycle() }
            throw e
        }

        return SlicedSpriteFrameResult(
            framePaths = paths,
            previewBitmaps = previews,
            cols = grid.cols,
            rows = grid.rows,
            transparentBg = removeBg,
        )
    }

    /**
     * Builds a ready-to-play animated [LayerData] whose frames display the sliced PNG paths.
     * Repeats cleanly when [projectFrameCount] exceeds the clip length.
     */
    fun buildAnimatedLayerFromPaths(
        layerName: String,
        framePaths: List<String>,
        projectFrameCount: Int,
        startFrameIndex: Int = 0,
        loopAcrossTimeline: Boolean = true,
    ): LayerData {
        val count = max(projectFrameCount, framePaths.size).coerceAtLeast(1)
        val frames = List(count) { idx ->
            val rel = idx - startFrameIndex
            val path = when {
                framePaths.isEmpty() -> null
                rel < 0 -> null
                loopAcrossTimeline -> framePaths[rel % framePaths.size]
                rel < framePaths.size -> framePaths[rel]
                else -> framePaths.last()
            }
            FrameData(backgroundImagePath = path)
        }
        return LayerData(name = layerName.take(28).ifBlank { "AI Clip" }, frames = frames)
    }

    /**
     * Builds a reusable animated [SymbolItem] ready for My Assets and cloud sync.
     */
    fun buildAnimatedSymbolFromPaths(
        name: String,
        framePaths: List<String>,
        fps: Int = 12,
        transparentBg: Boolean = true,
    ): SymbolItem = SymbolItem(
        name = name.take(24).ifBlank { "AI Clip" },
        elements = emptyList(),
        imagePath = framePaths.firstOrNull(),
        frames = framePaths.map { FrameData(backgroundImagePath = it) },
        fps = fps.coerceIn(4, 24),
        isTransparentBg = transparentBg,
    )
}
