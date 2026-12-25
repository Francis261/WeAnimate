package com.example.engine

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.util.UUID

/**
 * Lightweight MediaRecorder wrapper for recording AAC voiceovers & SFX straight onto the timeline.
 */
class VoiceRecorderEngine {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L
    private var isStarted: Boolean = false

    val isRecording: Boolean
        get() = recorder != null && isStarted

    val elapsedMs: Long
        get() = if (recorder != null && isStarted) (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L) else 0L

    @Suppress("DEPRECATION")
    fun startRecording(context: Context, audioDir: File): Boolean {
        if (recorder != null) return false
        audioDir.mkdirs()
        val dest = File(audioDir, "voice_${UUID.randomUUID()}.m4a")
        return runCatching {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(96_000)
            mr.setAudioSamplingRate(44_100)
            mr.setOutputFile(dest.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            outputFile = dest
            startTimeMs = System.currentTimeMillis()
            isStarted = true
            true
        }.getOrElse {
            runCatching { dest.delete() }
            recorder = null
            outputFile = null
            isStarted = false
            false
        }
    }

    fun stopRecording(): File? {
        val mr = recorder ?: return null
        val file = outputFile
        val started = isStarted
        val duration = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L)
        recorder = null
        outputFile = null
        isStarted = false
        return runCatching {
            if (started && duration >= 250L) {
                mr.stop()
            }
            mr.release()
            file?.takeIf { started && duration >= 250L && it.exists() && it.length() > 0L }
        }.getOrElse {
            runCatching { mr.release() }
            runCatching { file?.delete() }
            null
        }
    }

    fun cancel() {
        val mr = recorder ?: return
        val file = outputFile
        val started = isStarted
        val duration = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L)
        recorder = null
        outputFile = null
        isStarted = false
        if (started && duration >= 250L) {
            runCatching { mr.stop() }
        }
        runCatching { mr.release() }
        runCatching { file?.delete() }
    }
}
