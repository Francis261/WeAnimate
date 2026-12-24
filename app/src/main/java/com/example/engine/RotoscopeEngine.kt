package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Extracts evenly spaced video frames using MediaMetadataRetriever so animators can
 * rotoscope / trace over real motion on a locked semi-transparent background layer.
 */
object RotoscopeEngine {

    suspend fun importVideoAsLayer(
        context: Context,
        videoUri: Uri,
        frameCount: Int,
        mediaDir: File,
        maxEdge: Int = 720,
        onProgress: (Float) -> Unit = {},
    ): LayerData? = withContext(Dispatchers.IO) {
        val safeFrames = frameCount.coerceIn(1, 48)
        mediaDir.mkdirs()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, videoUri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(100L)
                ?: return@withContext null

            val frames = mutableListOf<FrameData>()
            for (i in 0 until safeFrames) {
                val fraction = if (safeFrames == 1) 0f else i.toFloat() / (safeFrames - 1).toFloat()
                val timeUs = (fraction * durationMs * 1000L).toLong().coerceIn(0L, (durationMs - 10L).coerceAtLeast(0L) * 1000L)
                val rawBmp = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(timeUs)

                val savedPath = if (rawBmp != null) {
                    val scaled = scaleDownIfNeeded(rawBmp, maxEdge)
                    val outFile = File(mediaDir, "roto_${UUID.randomUUID()}.jpg")
                    FileOutputStream(outFile).use { out ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    }
                    if (scaled !== rawBmp) rawBmp.recycle()
                    scaled.recycle()
                    outFile.absolutePath
                } else null

                frames.add(FrameData(backgroundImagePath = savedPath))
                onProgress((i + 1).toFloat() / safeFrames.toFloat())
            }

            LayerData(
                name = "Rotoscope",
                isVisible = true,
                isLocked = true,
                opacity = 0.45f,
                frames = frames,
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxEdge: Int): Bitmap {
        val longest = maxOf(src.width, src.height)
        if (longest <= maxEdge) return src
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val w = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (src.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }
}
