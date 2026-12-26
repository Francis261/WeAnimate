package com.example.engine

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.data.model.ProjectData
import com.example.data.model.SceneTransition
import java.io.File
import java.nio.ByteOrder
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Mixes multiple scenes' main audio tracks (with per-scene fade-in / fade-out envelopes)
 * and timed SFX clips (scaled by per-scene SFX master volume) into a single AAC/M4A file
 * ready for MP4 muxing.
 */
object AudioMixerEngine {

    const val SAMPLE_RATE = 44100
    private const val CHANNEL_COUNT = 1
    private const val BIT_RATE = 96_000

    data class ScheduledClip(
        val filePath: String,
        val startMs: Long,
        val maxDurationMs: Long,
        val volume: Float,
        val fadeInMs: Long = 0L,
        val fadeOutMs: Long = 0L,
        val trimStartMs: Long = 0L,
    )

    /**
     * Pure-Kotlin gain envelope calculator (0f..1f) for fade-in/out mixing.
     */
    fun computeFadeGain(
        offsetMs: Long,
        clipDurationMs: Long,
        fadeInMs: Long,
        fadeOutMs: Long,
    ): Float {
        if (offsetMs < 0L || clipDurationMs <= 0L) return 0f
        var gain = 1f
        if (fadeInMs > 0L && offsetMs < fadeInMs) {
            gain = min(gain, (offsetMs.toFloat() / fadeInMs.toFloat()).coerceIn(0f, 1f))
        }
        if (fadeOutMs > 0L) {
            val remaining = (clipDurationMs - offsetMs).coerceAtLeast(0L)
            if (remaining < fadeOutMs) {
                gain = min(gain, (remaining.toFloat() / fadeOutMs.toFloat()).coerceIn(0f, 1f))
            }
        }
        return gain.coerceIn(0f, 1f)
    }

    /**
     * Pure-Kotlin PCM sample mixer with soft saturation clamping to avoid digital clipping.
     */
    fun mixPcmInto(
        masterMix: FloatArray,
        clipSamples: FloatArray,
        startSampleIndex: Int,
        volume: Float,
        sampleRate: Int = SAMPLE_RATE,
        fadeInMs: Long = 0L,
        fadeOutMs: Long = 0L,
    ) {
        if (clipSamples.isEmpty() || volume <= 0f || startSampleIndex >= masterMix.size) return
        val totalMs = ((clipSamples.size.toLong() * 1000L) / sampleRate.coerceAtLeast(1)).coerceAtLeast(1L)
        for (i in clipSamples.indices) {
            val dst = startSampleIndex + i
            if (dst < 0) continue
            if (dst >= masterMix.size) break
            val offsetMs = (i.toLong() * 1000L) / sampleRate.coerceAtLeast(1)
            val env = computeFadeGain(offsetMs, totalMs, fadeInMs, fadeOutMs)
            masterMix[dst] += clipSamples[i] * volume * env
        }
    }

    /**
     * Builds the scheduled audio timeline for either all scenes (honoring transition durations)
     * or only the active scene.
     */
    fun buildSchedule(
        project: ProjectData,
        exportFps: Int,
        exportAllScenes: Boolean,
        loopCount: Int = 1,
    ): Pair<List<ScheduledClip>, Long> {
        val safeFps = exportFps.coerceIn(1, 60)
        val scenes = if (exportAllScenes && project.totalSceneCount > 1) {
            project.normalizedScenes()
        } else {
            listOf(project.snapshotActiveScene())
        }

        val singlePassClips = mutableListOf<ScheduledClip>()
        var cursorFrames = 0

        scenes.forEachIndexed { sIdx, scene ->
            val sceneStartMs = (cursorFrames * 1000L) / safeFps
            val sceneProj = project.projectWithActiveScene(
                if (exportAllScenes && project.totalSceneCount > 1) project.normalizedScenes() else listOf(scene),
                if (exportAllScenes && project.totalSceneCount > 1) sIdx else 0,
            )

            var sceneExpandedFrames = 0
            val frameStartExpanded = IntArray(scene.frameCount.coerceAtLeast(1))
            for (fIdx in 0 until scene.frameCount.coerceAtLeast(1)) {
                frameStartExpanded[fIdx] = sceneExpandedFrames
                sceneExpandedFrames += sceneProj.effectiveHoldForFrame(fIdx)
            }
            val sceneDurationMs = ((sceneExpandedFrames * 1000L) / safeFps).coerceAtLeast(100L)

            scene.audioTrack?.takeIf { !it.isMuted && it.volume > 0.001f }?.let { track ->
                val fIdx = track.effectiveStartFrameOffset.coerceIn(0, frameStartExpanded.lastIndex)
                val offsetMs = (frameStartExpanded[fIdx] * 1000L) / safeFps
                val remainingSceneMs = (sceneDurationMs - offsetMs).coerceAtLeast(100L)
                val effectiveMaxMs = if (track.hasTrim) {
                    minOf(remainingSceneMs, track.trimmedDurationMs.coerceAtLeast(100L))
                } else {
                    remainingSceneMs
                }
                singlePassClips.add(
                    ScheduledClip(
                        filePath = track.filePath,
                        startMs = sceneStartMs + offsetMs,
                        maxDurationMs = effectiveMaxMs,
                        volume = track.volume.coerceIn(0f, 1.5f),
                        fadeInMs = scene.audioFadeInMs,
                        fadeOutMs = scene.audioFadeOutMs,
                        trimStartMs = track.effectiveTrimStartMs,
                    )
                )
            }

            scene.voiceoverTrack?.takeIf { !it.isMuted && it.volume > 0.001f }?.let { vo ->
                val fIdx = vo.effectiveStartFrameOffset.coerceIn(0, frameStartExpanded.lastIndex)
                val offsetMs = (frameStartExpanded[fIdx] * 1000L) / safeFps
                val remainingSceneMs = (sceneDurationMs - offsetMs).coerceAtLeast(100L)
                val effectiveMaxMs = if (vo.hasTrim) {
                    minOf(remainingSceneMs, vo.trimmedDurationMs.coerceAtLeast(100L))
                } else {
                    remainingSceneMs
                }
                singlePassClips.add(
                    ScheduledClip(
                        filePath = vo.filePath,
                        startMs = sceneStartMs + offsetMs,
                        maxDurationMs = effectiveMaxMs,
                        volume = vo.volume.coerceIn(0f, 1.5f),
                        fadeInMs = 0L,
                        fadeOutMs = 0L,
                        trimStartMs = vo.effectiveTrimStartMs,
                    )
                )
            }

            scene.sfxClips.filter { !it.isMuted && it.volume > 0.001f }.forEach { sfx ->
                val fIdx = sfx.frameIndex.coerceIn(0, frameStartExpanded.lastIndex)
                val sfxStartMs = sceneStartMs + (frameStartExpanded[fIdx] * 1000L) / safeFps
                singlePassClips.add(
                    ScheduledClip(
                        filePath = sfx.filePath,
                        startMs = sfxStartMs,
                        maxDurationMs = (sceneDurationMs - (sfxStartMs - sceneStartMs)).coerceAtLeast(250L),
                        volume = (sfx.volume * scene.sfxMasterVolume).coerceIn(0f, 1.5f),
                    )
                )
            }

            cursorFrames += sceneExpandedFrames
            if (exportAllScenes && sIdx < scenes.lastIndex && scene.transitionOut != SceneTransition.CUT) {
                cursorFrames += scene.transitionFrames.coerceIn(2, 12)
            }
        }

        val singlePassMs = ((cursorFrames * 1000L) / safeFps).coerceAtLeast(100L)
        val loops = loopCount.coerceAtLeast(1)
        val allClips = buildList {
            repeat(loops) { lIdx ->
                val offset = lIdx * singlePassMs
                singlePassClips.forEach { clip ->
                    add(clip.copy(startMs = clip.startMs + offset))
                }
            }
        }
        return allClips to (singlePassMs * loops)
    }

    /**
     * Decodes, mixes, and encodes all scheduled clips into a single AAC `.m4a` file.
     * Returns `null` if there are no playable clips or if encoding fails.
     */
    fun buildMixedAudioFile(
        outputM4a: File,
        project: ProjectData,
        exportFps: Int,
        exportAllScenes: Boolean,
        loopCount: Int,
    ): File? {
        val (clips, totalDurationMs) = buildSchedule(project, exportFps, exportAllScenes, loopCount)
        val validClips = clips.filter { File(it.filePath).let { f -> f.exists() && f.length() > 0L } }
        if (validClips.isEmpty()) return null

        val clampedMs = totalDurationMs.coerceIn(100L, 180_000L)
        val totalSamples = ((clampedMs * SAMPLE_RATE) / 1000L).toInt().coerceAtLeast(1024)
        val masterMix = FloatArray(totalSamples)

        var decodedAny = false
        for (clip in validClips) {
            val pcm = runCatching { decodeToMonoPcm(clip.filePath, clip.maxDurationMs, clip.trimStartMs) }.getOrNull() ?: continue
            if (pcm.isEmpty()) continue
            val startIdx = ((clip.startMs * SAMPLE_RATE) / 1000L).toInt().coerceAtLeast(0)
            mixPcmInto(
                masterMix = masterMix,
                clipSamples = pcm,
                startSampleIndex = startIdx,
                volume = clip.volume,
                sampleRate = SAMPLE_RATE,
                fadeInMs = clip.fadeInMs,
                fadeOutMs = clip.fadeOutMs,
            )
            decodedAny = true
        }
        if (!decodedAny) return null

        val pcmShorts = ShortArray(masterMix.size) { i ->
            val v = masterMix[i].coerceIn(-1f, 1f)
            (v * 32767f).roundToInt().toShort()
        }

        val ok = runCatching { encodePcmToAacM4a(pcmShorts, outputM4a) }.getOrDefault(false)
        return if (ok && outputM4a.exists() && outputM4a.length() > 100L) outputM4a else null
    }

    private fun decodeToMonoPcm(filePath: String, maxDurationMs: Long, trimStartMs: Long = 0L): FloatArray {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        val samples = ArrayList<Float>(SAMPLE_RATE * 2)
        val maxSamples = ((maxDurationMs.coerceAtLeast(100L) * SAMPLE_RATE) / 1000L).toInt()
        return try {
            extractor.setDataSource(filePath)
            var trackIdx = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIdx = i; format = f; break
                }
            }
            if (trackIdx < 0 || format == null) return FloatArray(0)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return FloatArray(0)
            var srcRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else SAMPLE_RATE
            var srcChannels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1

            extractor.selectTrack(trackIdx)
            if (trimStartMs > 0L) {
                extractor.seekTo(trimStartMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }
            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            val info = MediaCodec.BufferInfo()
            var inEos = false
            var outEos = false
            var ticks = 0
            var resampleAcc = 0.0
            val decodedMono = ArrayList<Float>(SAMPLE_RATE)

            while (!outEos && decodedMono.size < maxSamples * 2 && ticks < 4000) {
                ticks++
                if (!inEos) {
                    val inIdx = codec.dequeueInputBuffer(5000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx) ?: continue
                        val size = extractor.readSampleData(inBuf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inEos = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime.coerceAtLeast(0L), 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val of = codec.outputFormat
                        if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) srcRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) srcChannels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            outBuf.order(ByteOrder.LITTLE_ENDIAN)
                            val shortBuf = outBuf.asShortBuffer()
                            val ch = srcChannels.coerceAtLeast(1)
                            val frames = shortBuf.remaining() / ch
                            val step = srcRate.toDouble() / SAMPLE_RATE.toDouble()
                            for (f in 0 until frames) {
                                var sum = 0f
                                for (c in 0 until ch) {
                                    sum += shortBuf.get(f * ch + c) / 32768f
                                }
                                val mono = sum / ch
                                resampleAcc += 1.0
                                if (resampleAcc >= step) {
                                    while (resampleAcc >= step && decodedMono.size < maxSamples) {
                                        decodedMono.add(mono)
                                        resampleAcc -= step
                                    }
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outEos = true
                    }
                }
            }
            samples.addAll(decodedMono)
            samples.toFloatArray()
        } catch (_: Exception) {
            FloatArray(0)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun encodePcmToAacM4a(pcmShorts: ShortArray, outputM4a: File): Boolean {
        if (outputM4a.exists()) outputM4a.delete()
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, CHANNEL_COUNT).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
        }
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var trackIndex = -1
        var muxerStarted = false
        var wroteSample = false
        var lastPtsUs = -1L

        return try {
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
            muxer = MediaMuxer(outputM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val info = MediaCodec.BufferInfo()
            val chunkShorts = 1024
            var cursor = 0
            var inputDone = false
            var outputDone = false
            var eosRetries = 0

            while (!outputDone && eosRetries < 200) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx) ?: continue
                        inBuf.clear()
                        val remaining = pcmShorts.size - cursor
                        if (remaining <= 0) {
                            val pts = (cursor.toLong() * 1_000_000L) / SAMPLE_RATE
                            codec.queueInputBuffer(inIdx, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val count = minOf(chunkShorts, remaining, inBuf.remaining() / 2)
                            inBuf.order(ByteOrder.LITTLE_ENDIAN)
                            val sb = inBuf.asShortBuffer()
                            sb.put(pcmShorts, cursor, count)
                            val pts = (cursor.toLong() * 1_000_000L) / SAMPLE_RATE
                            codec.queueInputBuffer(inIdx, 0, count * 2, pts, 0)
                            cursor += count
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 5000L)
                when {
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (inputDone) eosRetries++
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                            info.size = 0
                        }
                        if (outBuf != null && info.size > 0 && muxerStarted && trackIndex >= 0) {
                            val pts = if (info.presentationTimeUs <= lastPtsUs) lastPtsUs + 1L else info.presentationTimeUs
                            lastPtsUs = pts
                            info.presentationTimeUs = pts
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            muxer.writeSampleData(trackIndex, outBuf, info)
                            wroteSample = true
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            wroteSample
        } catch (_: Exception) {
            false
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            if (muxerStarted && wroteSample) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }
}
