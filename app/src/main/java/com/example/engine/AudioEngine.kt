package com.example.engine

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import com.example.data.model.AudioTrackData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

object AudioEngine {

    /**
     * Copies a user-picked audio document to app-private storage, reads metadata,
     * and extracts normalized waveform peaks for timeline visualization.
     */
    suspend fun importAudioTrack(
        context: Context,
        uri: Uri,
        audioDir: File,
        barCount: Int = 96,
    ): AudioTrackData? = withContext(Dispatchers.IO) {
        runCatching {
            audioDir.mkdirs()
            val displayName = resolveDisplayName(context, uri) ?: "Audio Track"
            val ext = displayName.substringAfterLast('.', "m4a").lowercase().take(4).ifBlank { "m4a" }
            val destFile = File(audioDir, "audio_${UUID.randomUUID()}.$ext")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output -> input.copyTo(output) }
            } ?: return@withContext null

            if (!destFile.exists() || destFile.length() == 0L) return@withContext null

            val durationMs = readDurationMs(destFile.absolutePath)
            val peaks = extractWaveformPeaks(destFile.absolutePath, barCount)

            AudioTrackData(
                filePath = destFile.absolutePath,
                displayName = displayName,
                durationMs = durationMs.coerceAtLeast(100L),
                volume = 1f,
                isMuted = false,
                waveformPeaks = peaks,
            )
        }.getOrNull()
    }

    suspend fun createTrackFromFile(
        file: File,
        displayName: String,
        barCount: Int = 96,
    ): AudioTrackData? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() == 0L) return@withContext null
        runCatching {
            val durationMs = readDurationMs(file.absolutePath)
            val peaks = extractWaveformPeaks(file.absolutePath, barCount)
            AudioTrackData(
                filePath = file.absolutePath,
                displayName = displayName,
                durationMs = durationMs.coerceAtLeast(100L),
                volume = 1f,
                isMuted = false,
                waveformPeaks = peaks,
            )
        }.getOrNull()
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun readDurationMs(filePath: String): Long {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(filePath)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { mmr.release() }
        }
    }

    /**
     * Decodes a fast subset of PCM samples via MediaExtractor + MediaCodec to produce real waveform bars.
     */
    private fun extractWaveformPeaks(filePath: String, barCount: Int): List<Float> {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(filePath)
            var audioTrackIdx = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    format = f
                    break
                }
            }
            if (audioTrackIdx < 0 || format == null) return List(barCount) { 0.25f }
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return List(barCount) { 0.25f }
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else 1L

            extractor.selectTrack(audioTrackIdx)
            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            val bins = FloatArray(barCount)
            val counts = IntArray(barCount)
            val info = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false
            var safetyTicks = 0

            while (!sawOutputEos && safetyTicks < 600) {
                safetyTicks++
                if (!sawInputEos) {
                    val inIdx = codec.dequeueInputBuffer(5000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx) ?: continue
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sawInputEos = true
                        } else {
                            val pts = extractor.sampleTime
                            codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5000L)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        val bin = ((info.presentationTimeUs.toDouble() / durationUs.coerceAtLeast(1L)) * barCount)
                            .toInt().coerceIn(0, barCount - 1)
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        outBuf.order(ByteOrder.LITTLE_ENDIAN)
                        val shortBuf = outBuf.asShortBuffer()
                        var sumSq = 0.0
                        var n = 0
                        val stride = max(1, shortBuf.remaining() / 64)
                        var idx = 0
                        while (idx < shortBuf.remaining()) {
                            val v = shortBuf.get(idx) / 32768f
                            sumSq += v * v
                            n++
                            idx += stride
                        }
                        if (n > 0) {
                            val rms = sqrt(sumSq / n).toFloat()
                            bins[bin] = max(bins[bin], rms)
                            counts[bin]++
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) sawOutputEos = true
                }
            }

            val maxPeak = bins.maxOrNull()?.takeIf { it > 0.01f } ?: 1f
            bins.map { (it / maxPeak).coerceIn(0.08f, 1f) }
        } catch (_: Exception) {
            List(barCount) { i -> 0.2f + 0.5f * abs(kotlin.math.sin(i * 0.45f)) }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }
}

/**
 * Lightweight MediaPlayer wrapper synced to the animation editor timeline.
 */
class TimelineAudioPlayer {
    private var player: MediaPlayer? = null
    private var currentPath: String? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingPause: Runnable? = null

    @Synchronized
    fun prepare(track: com.example.data.model.AudioTrackData?) {
        if (track == null || !File(track.filePath).exists()) {
            release()
            return
        }
        if (currentPath == track.filePath && player != null) {
            val vol = if (track.isMuted) 0f else track.volume.coerceIn(0f, 1f)
            runCatching { player?.setVolume(vol, vol) }
            return
        }
        release()
        runCatching {
            player = MediaPlayer().apply {
                setDataSource(track.filePath)
                prepare()
                val vol = if (track.isMuted) 0f else track.volume.coerceIn(0f, 1f)
                setVolume(vol, vol)
                currentPath = track.filePath
            }
        }
    }

    @Synchronized
    fun startFrom(positionMs: Long, track: com.example.data.model.AudioTrackData?) {
        cancelPendingPause()
        prepare(track)
        val p = player ?: return
        if (track == null || track.isMuted) return
        runCatching {
            val safePos = positionMs.coerceIn(0L, (p.duration - 20).coerceAtLeast(0).toLong()).toInt()
            p.seekTo(safePos)
            if (!p.isPlaying) p.start()
        }
    }

    /**
     * Plays a brief audio snippet (~120ms) starting at [positionMs] during timeline scrubbing.
     */
    @Synchronized
    fun scrubSnippet(
        positionMs: Long,
        track: com.example.data.model.AudioTrackData?,
        durationMs: Long = 120L,
    ) {
        if (track == null || track.isMuted) return
        cancelPendingPause()
        prepare(track)
        val p = player ?: return
        runCatching {
            val maxPos = (p.duration - 40).coerceAtLeast(0).toLong()
            val safePos = positionMs.coerceIn(0L, maxPos).toInt()
            val vol = track.volume.coerceIn(0f, 1f)
            p.setVolume(vol, vol)
            p.seekTo(safePos)
            if (!p.isPlaying) p.start()
            val pauseTask = Runnable { pause() }
            pendingPause = pauseTask
            mainHandler.postDelayed(pauseTask, durationMs.coerceIn(60L, 250L))
        }
    }

    @Synchronized
    fun setGain(multiplier: Float, track: com.example.data.model.AudioTrackData?) {
        val p = player ?: return
        if (track == null || track.isMuted) {
            runCatching { p.setVolume(0f, 0f) }
            return
        }
        val vol = (track.volume * multiplier).coerceIn(0f, 1f)
        runCatching { p.setVolume(vol, vol) }
    }

    @Synchronized
    fun pause() {
        cancelPendingPause()
        runCatching { if (player?.isPlaying == true) player?.pause() }
    }

    private fun cancelPendingPause() {
        pendingPause?.let { mainHandler.removeCallbacks(it) }
        pendingPause = null
    }

    @Synchronized
    fun release() {
        cancelPendingPause()
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
        currentPath = null
    }
}
