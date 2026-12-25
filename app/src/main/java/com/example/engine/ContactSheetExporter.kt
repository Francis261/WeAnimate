package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.data.model.ProjectData
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil

object ContactSheetExporter {

    /**
     * Exports a dark-studio numbered Contact Sheet / Filmstrip PNG containing every frame
     * with its frame index and timestamp.
     */
    fun exportContactSheet(
        project: ProjectData,
        outputFile: File,
        columns: Int = 4,
    ): File {
        val count = project.frameCount.coerceAtLeast(1)
        val cols = columns.coerceIn(2, 6).coerceAtMost(count)
        val rows = ceil(count.toFloat() / cols.toFloat()).toInt().coerceAtLeast(1)

        val cellW = 280
        val aspect = project.aspectRatio.coerceIn(0.5f, 2.0f)
        val cellH = (cellW / aspect).toInt().coerceIn(160, 380)
        val pad = 18
        val labelH = 30
        val headerH = 74

        val totalW = pad + cols * (cellW + pad)
        val totalH = headerH + pad + rows * (cellH + labelH + pad)

        val sheet = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.parseColor("#0D0D14"))

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A5A5BA")
            textSize = 18f
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF1F71")
            textSize = 16f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A2A3B")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#181824")
            style = Paint.Style.FILL
        }

        canvas.drawText(project.title, pad.toFloat(), 36f, titlePaint)
        canvas.drawText(
            "${project.frameCount} frames · ${project.fps} FPS · ${project.formattedDuration()} · WeAnimate Contact Sheet",
            pad.toFloat(),
            60f,
            metaPaint,
        )

        for (i in 0 until count) {
            val r = i / cols
            val c = i % cols
            val left = pad + c * (cellW + pad)
            val top = headerH + pad + r * (cellH + labelH + pad)

            val thumb = CanvasRenderer.renderProjectFrameToBitmap(
                project = project,
                frameIndex = i,
                width = cellW,
                height = cellH,
                includeOnionSkin = false,
                includeGrid = false,
                applyCamera = true,
            )
            canvas.drawBitmap(thumb, left.toFloat(), top.toFloat(), null)
            thumb.recycle()

            canvas.drawRoundRect(
                RectF(left.toFloat(), top.toFloat(), (left + cellW).toFloat(), (top + cellH).toFloat()),
                8f,
                8f,
                borderPaint,
            )

            canvas.drawRect(
                left.toFloat(),
                (top + cellH).toFloat(),
                (left + cellW).toFloat(),
                (top + cellH + labelH).toFloat(),
                badgeBg,
            )
            val sec = if (project.fps > 0) i.toFloat() / project.fps.toFloat() else 0f
            canvas.drawText("F${(i + 1).toString().padStart(2, '0')}", (left + 8).toFloat(), (top + cellH + 20).toFloat(), accentPaint)
            canvas.drawText("${"%.2f".format(sec)}s", (left + cellW - 62).toFloat(), (top + cellH + 20).toFloat(), metaPaint)
        }

        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { out ->
            sheet.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        sheet.recycle()
        return outputFile
    }
}
