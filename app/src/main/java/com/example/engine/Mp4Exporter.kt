package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.Surface
import androidx.core.content.FileProvider
import com.example.data.model.ExportFormat
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer

/**
 * Native Android MediaCodec + MediaMuxer H.264 MP4 exporter.
 * Supports frame-hold sequences (expandedFrameIndices), Surface + YUV420 ByteBuffer fallback,
 * and optional audio track muxing for AAC/M4A/MP4-compatible audio tracks.
 */
object Mp4Exporter {

    fun encode(
        outputFile: File,
        width: Int,
        height: Int,
        fps: Int,
        loopCount: Int,
        frameCount: Int,
        frameProvider: (index: Int) -> Bitmap,
        expandedFrameIndices: List<Int>? = null,
        audioFilePath: String? = null,
        onProgress: (Float) -> Unit = {},
    ) {
        val safeW = ((width / 2) * 2).coerceAtLeast(16)
        val safeH = ((height / 2) * 2).coerceAtLeast(16)
        val safeFps = fps.coerceIn(1, 60)
        val singlePass = expandedFrameIndices?.takeIf { it.isNotEmpty() } ?: List(frameCount) { it }
        val timelineSequence = buildList {
            repeat(loopCount.coerceAtLeast(1)) { addAll(singlePass) }
        }
        val totalFrames = timelineSequence.size.coerceAtLeast(1)

        outputFile.parentFile?.mkdirs()
        val videoOnlyFile = if (audioFilePath != null && File(audioFilePath).exists()) {
            File(outputFile.parentFile, "tmp_vid_${System.currentTimeMillis()}.mp4")
        } else {
            outputFile
        }
        if (videoOnlyFile.exists()) videoOnlyFile.delete()

        // Prefer exact-PTS ByteBuffer encoding so frame timing & emulator codecs stay rock-solid;
        // fall back to Surface encoding only if a device lacks a compatible YUV420 encoder.
        val byteBufferResult = runCatching {
            encodeWithByteBuffer(
                outputFile = videoOnlyFile,
                width = safeW,
                height = safeH,
                fps = safeFps,
                uniqueFrameCount = frameCount,
                timelineSequence = timelineSequence,
                frameProvider = frameProvider,
                onProgress = { p -> onProgress(p * 0.9f) },
            )
        }
        if (byteBufferResult.isFailure || !videoOnlyFile.exists() || videoOnlyFile.length() <= 100) {
            if (videoOnlyFile.exists()) videoOnlyFile.delete()
            encodeWithSurface(
                outputFile = videoOnlyFile,
                width = safeW,
                height = safeH,
                fps = safeFps,
                uniqueFrameCount = frameCount,
                timelineSequence = timelineSequence,
                frameProvider = frameProvider,
                onProgress = { p -> onProgress(p * 0.9f) },
            )
        }

        // Mux audio track if provided & compatible; otherwise keep clean video-only MP4
        if (videoOnlyFile !== outputFile && audioFilePath != null) {
            val videoDurationUs = (totalFrames * 1_000_000L) / safeFps
            val muxedOk = runCatching {
                muxAudioIntoMp4(videoOnlyFile, File(audioFilePath), outputFile, videoDurationUs)
            }.getOrDefault(false)
            if (muxedOk && outputFile.exists() && outputFile.length() > 100) {
                videoOnlyFile.delete()
            } else {
                if (outputFile.exists()) outputFile.delete()
                videoOnlyFile.renameTo(outputFile)
            }
        }
        onProgress(1f)
    }

    private fun muxAudioIntoMp4(
        videoFile: File,
        audioFile: File,
        outputFile: File,
        maxDurationUs: Long,
    ): Boolean {
        val vExtractor = MediaExtractor()
        val aExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var wroteVideoSample = false
        var wroteAudioSample = false
        return try {
            vExtractor.setDataSource(videoFile.absolutePath)
            var vTrack = -1
            var vFormat: MediaFormat? = null
            for (i in 0 until vExtractor.trackCount) {
                val f = vExtractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    vTrack = i; vFormat = f; break
                }
            }
            if (vTrack < 0 || vFormat == null) return false

            aExtractor.setDataSource(audioFile.absolutePath)
            var aTrack = -1
            var aFormat: MediaFormat? = null
            for (i in 0 until aExtractor.trackCount) {
                val f = aExtractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime == MediaFormat.MIMETYPE_AUDIO_AAC || mime.startsWith("audio/mp4a")) {
                    aTrack = i; aFormat = f; break
                }
            }
            if (aTrack < 0 || aFormat == null) return false

            vExtractor.selectTrack(vTrack)
            aExtractor.selectTrack(aTrack)

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outV = muxer.addTrack(vFormat)
            val outA = muxer.addTrack(aFormat)
            muxer.start()
            muxerStarted = true

            val buf = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()

            // Copy video samples with monotonic PTS
            var lastVideoPts = -1L
            while (true) {
                val size = vExtractor.readSampleData(buf, 0)
                if (size < 0) break
                val rawPts = vExtractor.sampleTime.coerceAtLeast(0L)
                val pts = if (rawPts <= lastVideoPts) lastVideoPts + 1L else rawPts
                lastVideoPts = pts
                info.offset = 0
                info.size = size
                info.presentationTimeUs = pts
                info.flags = if ((vExtractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                muxer.writeSampleData(outV, buf, info)
                wroteVideoSample = true
                vExtractor.advance()
            }

            // Copy audio samples up to video duration with monotonic PTS
            var lastAudioPts = -1L
            while (true) {
                val rawPts = aExtractor.sampleTime
                if (rawPts < 0 || rawPts > maxDurationUs) break
                val size = aExtractor.readSampleData(buf, 0)
                if (size < 0) break
                val pts = if (rawPts <= lastAudioPts) lastAudioPts + 1L else rawPts
                lastAudioPts = pts
                info.offset = 0
                info.size = size
                info.presentationTimeUs = pts
                info.flags = 0
                muxer.writeSampleData(outA, buf, info)
                wroteAudioSample = true
                aExtractor.advance()
            }
            wroteVideoSample
        } catch (_: Exception) {
            false
        } finally {
            runCatching { vExtractor.release() }
            runCatching { aExtractor.release() }
            if (muxerStarted && (wroteVideoSample || wroteAudioSample)) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private fun encodeWithSurface(
        outputFile: File,
        width: Int,
        height: Int,
        fps: Int,
        uniqueFrameCount: Int,
        timelineSequence: List<Int>,
        frameProvider: (index: Int) -> Bitmap,
        onProgress: (Float) -> Unit,
    ) {
        val bitRate = (width * height * fps * 0.14f).toInt().coerceIn(800_000, 12_000_000)
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        var wroteAnySample = false
        var lastPtsUs = -1L
        val frameDurationUs = 1_000_000L / fps.coerceAtLeast(1)
        var inputSurface: Surface? = null
        val bufferInfo = MediaCodec.BufferInfo()

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = codec.createInputSurface()
            codec.start()

            fun drain(endOfStream: Boolean) {
                if (endOfStream) codec.signalEndOfInputStream()
                var eosRetries = 0
                while (true) {
                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                            if (++eosRetries >= 150) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = muxer.addTrack(codec.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            eosRetries = 0
                            try {
                                val encodedData = codec.getOutputBuffer(outIdx)
                                if (encodedData != null) {
                                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                        bufferInfo.size = 0
                                    }
                                    if (bufferInfo.size > 0 && muxerStarted) {
                                        val pts = if (bufferInfo.presentationTimeUs <= lastPtsUs) {
                                            lastPtsUs + frameDurationUs
                                        } else {
                                            bufferInfo.presentationTimeUs
                                        }
                                        bufferInfo.presentationTimeUs = pts
                                        lastPtsUs = pts
                                        encodedData.position(bufferInfo.offset)
                                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                        muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                                        wroteAnySample = true
                                    }
                                }
                            } finally {
                                codec.releaseOutputBuffer(outIdx, false)
                            }
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            val cachedFrames = Array<Bitmap?>(uniqueFrameCount) { null }
            try {
                val total = timelineSequence.size
                for (i in timelineSequence.indices) {
                    val frameIdx = timelineSequence[i].coerceIn(0, (uniqueFrameCount - 1).coerceAtLeast(0))
                    val bmp = cachedFrames[frameIdx] ?: frameProvider(frameIdx).also {
                        cachedFrames[frameIdx] = it
                    }
                    val canvas = inputSurface.lockCanvas(null)
                    try {
                        canvas.drawBitmap(bmp, 0f, 0f, null)
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }
                    drain(endOfStream = false)
                    onProgress((i + 1).toFloat() / total.toFloat())
                }
                drain(endOfStream = true)
            } finally {
                cachedFrames.forEach { it?.recycle() }
            }
            if (!wroteAnySample) {
                throw IllegalStateException("Surface encoder produced no video frames.")
            }
        } finally {
            runCatching { inputSurface?.release() }
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted && wroteAnySample) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
        }
    }

    private fun encodeWithByteBuffer(
        outputFile: File,
        width: Int,
        height: Int,
        fps: Int,
        uniqueFrameCount: Int,
        timelineSequence: List<Int>,
        frameProvider: (index: Int) -> Bitmap,
        onProgress: (Float) -> Unit,
    ) {
        val codecInfo = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            .codecInfos
            .firstOrNull { info ->
                info.isEncoder && info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }
            } ?: throw IllegalStateException("No H.264 encoder available on this device.")

        val caps = codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val colorFormat = when {
            caps.colorFormats.contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar) ->
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
            caps.colorFormats.contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar) ->
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
            else -> MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
        }
        val useSemiPlanar = colorFormat != MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar

        val bitRate = (width * height * fps * 0.14f).toInt().coerceIn(800_000, 8_000_000)
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, colorFormat)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createByCodecName(codecInfo.name)
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        var wroteAnySample = false
        var lastPtsUs = -1L
        val bufferInfo = MediaCodec.BufferInfo()
        val frameDurationUs = 1_000_000L / fps.coerceAtLeast(1)

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            fun drain(endOfStream: Boolean) {
                var eosRetries = 0
                while (true) {
                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                            if (++eosRetries >= 150) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = muxer.addTrack(codec.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            eosRetries = 0
                            try {
                                val data = codec.getOutputBuffer(outIdx)
                                if (data != null) {
                                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                        bufferInfo.size = 0
                                    }
                                    if (bufferInfo.size > 0 && muxerStarted) {
                                        val pts = if (bufferInfo.presentationTimeUs <= lastPtsUs) {
                                            lastPtsUs + frameDurationUs
                                        } else {
                                            bufferInfo.presentationTimeUs
                                        }
                                        bufferInfo.presentationTimeUs = pts
                                        lastPtsUs = pts
                                        data.position(bufferInfo.offset)
                                        data.limit(bufferInfo.offset + bufferInfo.size)
                                        muxer.writeSampleData(trackIndex, data, bufferInfo)
                                        wroteAnySample = true
                                    }
                                }
                            } finally {
                                codec.releaseOutputBuffer(outIdx, false)
                            }
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            fun dequeueInputWithRetry(): Int {
                repeat(100) {
                    val idx = codec.dequeueInputBuffer(10_000L)
                    if (idx >= 0) return idx
                    drain(endOfStream = false)
                }
                return -1
            }

            val yuvSize = width * height * 3 / 2
            val argb = IntArray(width * height)
            val cachedYuv = Array<ByteArray?>(uniqueFrameCount) { null }
            val total = timelineSequence.size

            for (i in timelineSequence.indices) {
                val frameIdx = timelineSequence[i].coerceIn(0, (uniqueFrameCount - 1).coerceAtLeast(0))
                val frameYuv = cachedYuv[frameIdx] ?: run {
                    val bmp = frameProvider(frameIdx)
                    val scaled = if (bmp.width != width || bmp.height != height) {
                        Bitmap.createScaledBitmap(bmp, width, height, true)
                    } else bmp
                    scaled.getPixels(argb, 0, width, 0, 0, width, height)
                    if (scaled !== bmp) scaled.recycle()
                    bmp.recycle()
                    val buf = ByteArray(yuvSize)
                    argbToYuv420(argb, buf, width, height, useSemiPlanar)
                    cachedYuv[frameIdx] = buf
                    buf
                }

                val inIdx = dequeueInputWithRetry()
                if (inIdx >= 0) {
                    val inBuf = codec.getInputBuffer(inIdx)
                    inBuf?.clear()
                    inBuf?.put(frameYuv)
                    codec.queueInputBuffer(inIdx, 0, frameYuv.size, i * frameDurationUs, 0)
                }
                drain(endOfStream = false)
                onProgress((i + 1).toFloat() / total.toFloat())
            }

            val eosIdx = dequeueInputWithRetry()
            if (eosIdx >= 0) {
                codec.queueInputBuffer(eosIdx, 0, 0, total * frameDurationUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
            drain(endOfStream = true)
            if (!wroteAnySample) {
                throw IllegalStateException("ByteBuffer encoder produced no video frames.")
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted && wroteAnySample) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
        }
    }

    private fun argbToYuv420(argb: IntArray, out: ByteArray, w: Int, h: Int, semiPlanar: Boolean) {
        val frameSize = w * h
        var yIndex = 0
        var uvIndex = frameSize
        var uIndex = frameSize
        var vIndex = frameSize + frameSize / 4
        var index = 0
        for (j in 0 until h) {
            for (i in 0 until w) {
                val c = argb[index++]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                out[yIndex++] = y.coerceIn(0, 255).toByte()
                if (j % 2 == 0 && i % 2 == 0) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    if (semiPlanar) {
                        out[uvIndex++] = u.coerceIn(0, 255).toByte()
                        out[uvIndex++] = v.coerceIn(0, 255).toByte()
                    } else {
                        out[uIndex++] = u.coerceIn(0, 255).toByte()
                        out[vIndex++] = v.coerceIn(0, 255).toByte()
                    }
                }
            }
        }
    }

    fun shareExportedFile(context: Context, filePath: String, format: ExportFormat, title: String): Boolean {
        val file = File(filePath)
        if (!file.exists()) return false
        return runCatching {
            val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share $title").apply {
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun saveToGallery(context: Context, filePath: String, format: ExportFormat, title: String): Result<Uri> =
        runCatching {
            val file = File(filePath)
            if (!file.exists()) error("Exported file not found")
            val safeName = title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "weanimate" }
            val fileName = "${safeName}_${System.currentTimeMillis()}.${format.extension}"

            val resolver = context.contentResolver
            val (collection, values) = if (format == ExportFormat.MP4 || format == ExportFormat.TIMELAPSE) {
                val col = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                val cv = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, format.mimeType)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/WeAnimate")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                }
                col to cv
            } else {
                val col = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val cv = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/WeAnimate")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                col to cv
            }

            val uri = resolver.insert(collection, values) ?: error("Unable to create gallery entry")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(file).use { input -> input.copyTo(out) }
                } ?: error("Unable to write to gallery stream")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
            uri
        }
}
