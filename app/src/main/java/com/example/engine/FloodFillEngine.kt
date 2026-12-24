package com.example.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.model.ProjectData
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.abs

/**
 * Scanline BFS flood fill engine for true cartoon paint-bucket fills inside closed outlines,
 * plus exact composite color picking for the Eyedropper tool.
 */
object FloodFillEngine {

    /**
     * Renders the active frame, performs a fast tolerance-based flood fill starting at (normX, normY),
     * saves ONLY the newly filled region as a transparent PNG patch (with slight edge dilation to avoid
     * white anti-aliasing fringes), and returns its file path.
     */
    fun floodFillRegionToPng(
        project: ProjectData,
        layerIndex: Int,
        frameIndex: Int,
        normX: Float,
        normY: Float,
        fillColorArgb: Long,
        opacity: Float,
        fillsDir: File,
        tolerance: Int = 46,
    ): String? {
        val baseSize = 420
        val w = if (project.aspectRatio >= 1f) baseSize else (baseSize * project.aspectRatio).toInt().coerceAtLeast(180)
        val h = if (project.aspectRatio >= 1f) (baseSize / project.aspectRatio).toInt().coerceAtLeast(180) else baseSize

        // Render composite (all visible layers up to active layer) so fills respect outlines on BG or active layer
        val source = CanvasRenderer.renderProjectFrameToBitmap(
            project = project,
            frameIndex = frameIndex,
            width = w,
            height = h,
            includeOnionSkin = false,
            includeGrid = false,
            activeLayerIndex = layerIndex,
        )

        val sx = (normX * w).toInt().coerceIn(0, w - 1)
        val sy = (normY * h).toInt().coerceIn(0, h - 1)

        val srcPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)
        source.recycle()

        val targetColor = srcPixels[sy * w + sx]
        val tr = (targetColor shr 16) and 0xFF
        val tg = (targetColor shr 8) and 0xFF
        val tb = targetColor and 0xFF

        val finalAlpha = (opacity.coerceIn(0f, 1f) * 255f).toInt()
        val fillRgb = (fillColorArgb.toInt() and 0x00FFFFFF) or (finalAlpha shl 24)

        val mask = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        fun matches(color: Int): Boolean {
            val r = (color shr 16) and 0xFF
            val g = (color shr 8) and 0xFF
            val b = color and 0xFF
            return abs(r - tr) <= tolerance && abs(g - tg) <= tolerance && abs(b - tb) <= tolerance
        }

        val startIdx = sy * w + sx
        mask[startIdx] = true
        queue[tail++] = startIdx

        var filledCount = 0
        while (head < tail) {
            val idx = queue[head++]
            val x = idx % w
            val y = idx / w
            filledCount++

            // Scan left
            var lx = x - 1
            while (lx >= 0) {
                val nIdx = y * w + lx
                if (!mask[nIdx] && matches(srcPixels[nIdx])) {
                    mask[nIdx] = true
                    queue[tail++] = nIdx
                    lx--
                } else break
            }
            // Scan right
            var rx = x + 1
            while (rx < w) {
                val nIdx = y * w + rx
                if (!mask[nIdx] && matches(srcPixels[nIdx])) {
                    mask[nIdx] = true
                    queue[tail++] = nIdx
                    rx++
                } else break
            }

            // Enqueue matching pixels on row above and below
            val minX = lx + 1
            val maxX = rx - 1
            if (y > 0) {
                val rowOff = (y - 1) * w
                for (nx in minX..maxX) {
                    val nIdx = rowOff + nx
                    if (!mask[nIdx] && matches(srcPixels[nIdx])) {
                        mask[nIdx] = true
                        queue[tail++] = nIdx
                    }
                }
            }
            if (y < h - 1) {
                val rowOff = (y + 1) * w
                for (nx in minX..maxX) {
                    val nIdx = rowOff + nx
                    if (!mask[nIdx] && matches(srcPixels[nIdx])) {
                        mask[nIdx] = true
                        queue[tail++] = nIdx
                    }
                }
            }
        }

        if (filledCount == 0) return null

        // Build transparent output bitmap with 1px dilation so edges tuck cleanly beneath outlines
        val outPixels = IntArray(w * h)
        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                val idx = rowOff + x
                if (mask[idx]) {
                    outPixels[idx] = fillRgb
                } else {
                    val touches = (x > 0 && mask[idx - 1]) ||
                        (x < w - 1 && mask[idx + 1]) ||
                        (y > 0 && mask[idx - w]) ||
                        (y < h - 1 && mask[idx + w])
                    if (touches) {
                        outPixels[idx] = fillRgb
                    }
                }
            }
        }

        val outBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        outBmp.setPixels(outPixels, 0, w, 0, 0, w, h)

        fillsDir.mkdirs()
        val file = File(fillsDir, "fill_${UUID.randomUUID()}.png")
        FileOutputStream(file).use { out ->
            outBmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        outBmp.recycle()
        return file.absolutePath
    }

    /**
     * Exact composite color sampler for the Eyedropper tool.
     */
    fun pickColorAt(
        project: ProjectData,
        frameIndex: Int,
        normX: Float,
        normY: Float,
    ): Long {
        val w = 240
        val h = (240f / project.aspectRatio.coerceIn(0.4f, 2.5f)).toInt().coerceIn(100, 480)
        val bmp = CanvasRenderer.renderProjectFrameToBitmap(
            project = project,
            frameIndex = frameIndex,
            width = w,
            height = h,
            includeOnionSkin = false,
            includeGrid = false,
        )
        val px = (normX * w).toInt().coerceIn(0, w - 1)
        val py = (normY * h).toInt().coerceIn(0, h - 1)
        val color = bmp.getPixel(px, py)
        bmp.recycle()
        return (color.toLong() and 0x00FFFFFFL) or 0xFF000000L
    }
}
