package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.example.data.model.ProjectData
import com.example.data.model.SpriteSheetLayout
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * Exports all animation frames into a single game-ready Sprite Sheet PNG (Grid or Horizontal Strip).
 */
object SpriteSheetExporter {

    fun encode(
        outputFile: File,
        project: ProjectData,
        cellWidth: Int,
        cellHeight: Int,
        layout: SpriteSheetLayout,
        transparentBg: Boolean = false,
        onProgress: (Float) -> Unit = {},
    ): Pair<Int, Int> {
        val count = project.frameCount.coerceAtLeast(1)
        val (cols, rows) = when (layout) {
            SpriteSheetLayout.STRIP -> count to 1
            SpriteSheetLayout.GRID -> {
                val c = ceil(sqrt(count.toDouble())).toInt().coerceAtLeast(1)
                val r = ceil(count.toDouble() / c).toInt().coerceAtLeast(1)
                c to r
            }
        }

        // Guard max bitmap texture size to avoid OOM on large projects
        val maxSheetDim = 4096
        val rawW = cols * cellWidth
        val rawH = rows * cellHeight
        val scale = if (maxOf(rawW, rawH) > maxSheetDim) {
            maxSheetDim.toFloat() / maxOf(rawW, rawH)
        } else 1f
        val finalCellW = (cellWidth * scale).toInt().coerceAtLeast(32)
        val finalCellH = (cellHeight * scale).toInt().coerceAtLeast(32)
        val sheetW = cols * finalCellW
        val sheetH = rows * finalCellH

        val sheet = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        if (!transparentBg) {
            canvas.drawColor(project.backgroundColorArgb.toInt())
        } else {
            canvas.drawColor(Color.TRANSPARENT)
        }

        for (i in 0 until count) {
            val col = i % cols
            val row = i / cols
            val frameBmp = CanvasRenderer.renderProjectFrameToBitmap(
                project = project,
                frameIndex = i,
                width = finalCellW,
                height = finalCellH,
                includeOnionSkin = false,
                includeGrid = false,
                applyCamera = true,
            )
            canvas.drawBitmap(frameBmp, (col * finalCellW).toFloat(), (row * finalCellH).toFloat(), null)
            frameBmp.recycle()
            onProgress((i + 1).toFloat() / count.toFloat())
        }

        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { out ->
            sheet.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        sheet.recycle()
        return sheetW to sheetH
    }
}
