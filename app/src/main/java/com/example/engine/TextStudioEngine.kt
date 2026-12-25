package com.example.engine

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.data.model.AudioTrackData
import com.example.data.model.NormalizedPoint
import com.example.data.model.StrokeElement
import com.example.data.model.TextAnimationKind
import com.example.data.model.TextEffectKind
import com.example.data.model.TextFontFamily
import com.example.data.model.TextStylePreset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Core engine for WeAnimate Text Studio:
 * - Rich canvas typography rendering (fonts, styles, neon/glow/chrome/comic FX, rotation, letter spacing, multi-line)
 * - Kinetic keyframe/frame-by-frame text animation generator
 * - Real Android TextToSpeech synthesis to WAV for frame SFX or main audio track
 */
object TextStudioEngine {

    fun resolveTypeface(font: TextFontFamily, style: TextStylePreset): Typeface {
        val tfStyle = when (style) {
            TextStylePreset.BOLD, TextStylePreset.NEON, TextStylePreset.BOXED -> Typeface.BOLD
            TextStylePreset.ITALIC -> Typeface.ITALIC
            TextStylePreset.BOLD_ITALIC -> Typeface.BOLD_ITALIC
            TextStylePreset.PLAIN, TextStylePreset.OUTLINE -> Typeface.NORMAL
        }
        val baseFamily = when (font) {
            TextFontFamily.SANS -> Typeface.SANS_SERIF
            TextFontFamily.SERIF -> Typeface.SERIF
            TextFontFamily.MONO -> Typeface.MONOSPACE
            TextFontFamily.ROUNDED -> Typeface.create("sans-serif-medium", tfStyle)
            TextFontFamily.CONDENSED -> Typeface.create("sans-serif-condensed", tfStyle)
            TextFontFamily.CURSIVE -> Typeface.create("cursive", tfStyle)
        }
        return Typeface.create(baseFamily, tfStyle)
    }

    fun drawStyledText(
        canvas: Canvas,
        el: StrokeElement,
        width: Float,
        height: Float,
        baseScale: Float,
    ) {
        val rawText = el.textContent ?: return
        if (el.points.isEmpty()) return
        val pt = el.points.first()
        val lines = rawText.split('\n')
        val fontSizePx = (el.textSizeNorm * baseScale).coerceAtLeast(10f)
        val alphaInt = (el.opacity.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        val cx = pt.x * width
        val cy = pt.y * height
        val lineHeight = fontSizePx * 1.18f
        val startY = cy - ((lines.size - 1) * lineHeight) * 0.5f
        val tf = resolveTypeface(el.textFont, el.textStyle)
        val primaryColor = el.colorArgb.toInt()
        val fxColor = (el.textEffectColorArgb ?: defaultEffectColor(el.textEffect, el.colorArgb)).toInt()

        canvas.save()
        if (el.textRotationDeg != 0f) {
            canvas.rotate(el.textRotationDeg, cx, cy)
        }

        val measurePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = fontSizePx
            typeface = tf
            letterSpacing = el.textLetterSpacing.coerceIn(-0.08f, 0.5f)
            textAlign = Paint.Align.CENTER
        }

        // Optional pill backdrop for BOXED style
        if (el.textStyle == TextStylePreset.BOXED) {
            val maxLineW = lines.maxOfOrNull { measurePaint.measureText(it) } ?: fontSizePx
            val padX = fontSizePx * 0.42f
            val padY = fontSizePx * 0.24f
            val fm = measurePaint.fontMetrics
            val boxTop = startY + fm.ascent - padY
            val boxBottom = startY + (lines.size - 1) * lineHeight + fm.descent + padY
            val boxRect = RectF(cx - maxLineW * 0.5f - padX, boxTop, cx + maxLineW * 0.5f + padX, boxBottom)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (el.textEffectColorArgb != null) fxColor else Color.argb(220, 18, 18, 28)
                alpha = ((alphaInt / 255f) * Color.alpha(color)).roundToInt().coerceIn(0, 255)
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(boxRect, fontSizePx * 0.26f, fontSizePx * 0.26f, bgPaint)
        }

        // Background effect passes
        when (el.textEffect) {
            TextEffectKind.SHADOW -> {
                val sp = Paint(measurePaint).apply {
                    style = Paint.Style.FILL
                    color = fxColor
                    alpha = (alphaInt * 0.65f).roundToInt()
                }
                val off = (fontSizePx * 0.08f).coerceAtLeast(2f)
                lines.forEachIndexed { i, line -> canvas.drawText(line, cx + off, startY + i * lineHeight + off, sp) }
            }
            TextEffectKind.GLOW -> {
                val gp = Paint(measurePaint).apply {
                    style = Paint.Style.FILL
                    color = fxColor
                    alpha = (alphaInt * 0.85f).roundToInt()
                    maskFilter = BlurMaskFilter((fontSizePx * 0.22f).coerceAtLeast(4f), BlurMaskFilter.Blur.NORMAL)
                }
                lines.forEachIndexed { i, line -> canvas.drawText(line, cx, startY + i * lineHeight, gp) }
            }
            TextEffectKind.OUTLINE -> {
                val op = Paint(measurePaint).apply {
                    style = Paint.Style.STROKE
                    strokeJoin = Paint.Join.ROUND
                    strokeCap = Paint.Cap.ROUND
                    strokeWidth = (fontSizePx * 0.14f).coerceAtLeast(2.5f)
                    color = fxColor
                    alpha = alphaInt
                }
                lines.forEachIndexed { i, line -> canvas.drawText(line, cx, startY + i * lineHeight, op) }
            }
            TextEffectKind.COMIC_POP -> {
                val hardOff = (fontSizePx * 0.10f).coerceAtLeast(3f)
                val sp = Paint(measurePaint).apply {
                    style = Paint.Style.FILL
                    color = Color.BLACK
                    alpha = alphaInt
                }
                val op = Paint(measurePaint).apply {
                    style = Paint.Style.STROKE
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = (fontSizePx * 0.16f).coerceAtLeast(3f)
                    color = Color.BLACK
                    alpha = alphaInt
                }
                lines.forEachIndexed { i, line ->
                    val ly = startY + i * lineHeight
                    canvas.drawText(line, cx + hardOff, ly + hardOff, sp)
                    canvas.drawText(line, cx, ly, op)
                }
            }
            else -> Unit
        }

        // Extra neon core halo when NEON style is selected
        if (el.textStyle == TextStylePreset.NEON) {
            val np = Paint(measurePaint).apply {
                style = Paint.Style.FILL
                color = primaryColor
                alpha = (alphaInt * 0.9f).roundToInt()
                maskFilter = BlurMaskFilter((fontSizePx * 0.28f).coerceAtLeast(6f), BlurMaskFilter.Blur.NORMAL)
            }
            lines.forEachIndexed { i, line -> canvas.drawText(line, cx, startY + i * lineHeight, np) }
        }

        // Foreground text pass
        val fgPaint = Paint(measurePaint).apply {
            alpha = alphaInt
            if (el.textStyle == TextStylePreset.OUTLINE) {
                style = Paint.Style.STROKE
                strokeWidth = (fontSizePx * 0.065f).coerceAtLeast(2f)
                strokeJoin = Paint.Join.ROUND
                color = primaryColor
            } else {
                style = Paint.Style.FILL
                color = if (el.textStyle == TextStylePreset.NEON) Color.WHITE else primaryColor
                when (el.textEffect) {
                    TextEffectKind.GRADIENT -> {
                        shader = LinearGradient(
                            0f, startY - fontSizePx,
                            0f, startY + (lines.size - 1) * lineHeight + fontSizePx * 0.2f,
                            primaryColor, fxColor, Shader.TileMode.CLAMP,
                        )
                    }
                    TextEffectKind.CHROME -> {
                        shader = LinearGradient(
                            0f, startY - fontSizePx * 0.9f,
                            0f, startY + fontSizePx * 0.25f,
                            intArrayOf(
                                Color.WHITE,
                                Color.rgb(185, 200, 225),
                                Color.rgb(65, 76, 98),
                                Color.rgb(240, 245, 255),
                            ),
                            floatArrayOf(0f, 0.42f, 0.56f, 1f),
                            Shader.TileMode.CLAMP,
                        )
                    }
                    else -> Unit
                }
            }
        }
        lines.forEachIndexed { i, line -> canvas.drawText(line, cx, startY + i * lineHeight, fgPaint) }
        canvas.restore()
    }

    private fun defaultEffectColor(effect: TextEffectKind, primaryArgb: Long): Long = when (effect) {
        TextEffectKind.SHADOW -> 0xFF0A0A12
        TextEffectKind.GLOW -> primaryArgb
        TextEffectKind.OUTLINE -> 0xFF0A0A12
        TextEffectKind.GRADIENT -> 0xFF00D4FF
        TextEffectKind.CHROME -> 0xFFFFFFFF
        TextEffectKind.COMIC_POP -> 0xFFFFD166
        TextEffectKind.NONE -> 0xFF000000
    }

    /**
     * Pure frame-by-frame kinetic text generator. Returns the transformed [StrokeElement]
     * for [stepIndex] in `0 until totalSteps`.
     */
    fun computeAnimatedTextFrameElement(
        base: StrokeElement,
        animation: TextAnimationKind,
        stepIndex: Int,
        totalSteps: Int,
    ): StrokeElement {
        val text = base.textContent ?: return base
        val pt = base.points.firstOrNull() ?: NormalizedPoint(0.5f, 0.5f)
        val denom = (totalSteps - 1).coerceAtLeast(1)
        val t = (stepIndex.toFloat() / denom).coerceIn(0f, 1f)
        val baseId = UUID.randomUUID().toString()

        return when (animation) {
            TextAnimationKind.NONE -> base.copy(id = baseId, textAnimation = animation)
            TextAnimationKind.FADE_IN -> {
                val eased = t * t * (3f - 2f * t)
                base.copy(
                    id = baseId,
                    opacity = (base.opacity * (0.12f + 0.88f * eased)).coerceIn(0.05f, 1f),
                    textAnimation = animation,
                )
            }
            TextAnimationKind.TYPEWRITER -> {
                val charCount = ((text.length * t).roundToInt()).coerceIn(1, text.length.coerceAtLeast(1))
                val partial = if (stepIndex >= totalSteps - 1) text else text.take(charCount)
                base.copy(
                    id = baseId,
                    textContent = partial,
                    textAnimation = animation,
                )
            }
            TextAnimationKind.BOUNCE -> {
                val decay = (1f - t).coerceAtLeast(0f)
                val bounceOffset = -abs(sin(t * PI * 2.5)).toFloat() * 0.16f * decay
                base.copy(
                    id = baseId,
                    points = listOf(NormalizedPoint(pt.x, (pt.y + bounceOffset).coerceIn(0.08f, 0.92f))),
                    textAnimation = animation,
                )
            }
            TextAnimationKind.SLIDE_UP -> {
                val easeOut = 1f - (1f - t) * (1f - t)
                val yOffset = (1f - easeOut) * 0.22f
                base.copy(
                    id = baseId,
                    points = listOf(NormalizedPoint(pt.x, (pt.y + yOffset).coerceIn(0.08f, 0.92f))),
                    opacity = (base.opacity * (0.25f + 0.75f * easeOut)).coerceIn(0.1f, 1f),
                    textAnimation = animation,
                )
            }
            TextAnimationKind.ZOOM_POP -> {
                val scale = when {
                    t < 0.65f -> 0.35f + (t / 0.65f) * 0.82f
                    else -> 1.17f - ((t - 0.65f) / 0.35f) * 0.17f
                }
                base.copy(
                    id = baseId,
                    textSizeNorm = (base.textSizeNorm * scale).coerceIn(0.03f, 0.28f),
                    opacity = (base.opacity * (0.3f + 0.7f * (t * 1.4f).coerceIn(0f, 1f))).coerceIn(0.1f, 1f),
                    textAnimation = animation,
                )
            }
            TextAnimationKind.WAVE -> {
                val angle = (sin(t * PI * 2.0) * 8.0).toFloat()
                val bobY = (cos(t * PI * 2.0) * 0.03f).toFloat()
                base.copy(
                    id = baseId,
                    points = listOf(NormalizedPoint(pt.x, (pt.y + bobY).coerceIn(0.08f, 0.92f))),
                    textRotationDeg = base.textRotationDeg + angle,
                    textAnimation = animation,
                )
            }
        }
    }

    /**
     * Synthesizes spoken audio from [text] into a real WAV file via Android [TextToSpeech].
     * Returns the created [AudioTrackData], or null if TTS is unavailable on this device.
     */
    suspend fun synthesizeTextToAudio(
        context: Context,
        text: String,
        outputDir: File,
        pitch: Float = 1f,
        speechRate: Float = 1f,
    ): AudioTrackData? = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty()) return@withContext null
        if (!outputDir.exists()) outputDir.mkdirs()
        val outFile = File(outputDir, "tts_${System.currentTimeMillis()}.wav")

        val initDeferred = CompletableDeferred<Int>()
        var ttsRef: TextToSpeech? = null
        try {
            withContext(Dispatchers.Main) {
                ttsRef = TextToSpeech(context.applicationContext) { status ->
                    if (!initDeferred.isCompleted) initDeferred.complete(status)
                }
            }
            val initStatus = withTimeoutOrNull(8_000L) { initDeferred.await() } ?: TextToSpeech.ERROR
            val tts = ttsRef ?: return@withContext null
            if (initStatus != TextToSpeech.SUCCESS) return@withContext null

            val langResult = tts.setLanguage(Locale.getDefault())
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.US)
            }
            tts.setPitch(pitch.coerceIn(0.5f, 2.0f))
            tts.setSpeechRate(speechRate.coerceIn(0.5f, 2.0f))

            val synthDone = CompletableDeferred<Boolean>()
            val utteranceId = "weanimate_tts_${UUID.randomUUID()}"
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) {
                    if (id == utteranceId && !synthDone.isCompleted) synthDone.complete(true)
                }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == utteranceId && !synthDone.isCompleted) synthDone.complete(false)
                }
                override fun onError(id: String?, errorCode: Int) {
                    if (id == utteranceId && !synthDone.isCompleted) synthDone.complete(false)
                }
            })

            val params = Bundle()
            val queued = tts.synthesizeToFile(clean, params, outFile, utteranceId)
            if (queued != TextToSpeech.SUCCESS) return@withContext null
            val ok = withTimeoutOrNull(20_000L) { synthDone.await() } ?: false
            if (!ok || !outFile.exists() || outFile.length() == 0L) return@withContext null

            val durationMs = runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(outFile.absolutePath)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 1500L
                } finally {
                    retriever.release()
                }
            }.getOrDefault(1500L).coerceAtLeast(300L)

            val shortName = if (clean.length > 20) "${clean.take(18)}…" else clean
            AudioTrackData(
                filePath = outFile.absolutePath,
                displayName = "TTS: $shortName",
                durationMs = durationMs,
                volume = 1f,
                isMuted = false,
                waveformPeaks = buildFallbackWaveform(durationMs),
            )
        } finally {
            runCatching {
                ttsRef?.stop()
                ttsRef?.shutdown()
            }
        }
    }

    private fun buildFallbackWaveform(durationMs: Long): List<Float> {
        val bins = ((durationMs / 80L).toInt()).coerceIn(12, 48)
        return List(bins) { idx ->
            val env = sin((idx.toFloat() / bins.coerceAtLeast(1)) * PI).toFloat().coerceAtLeast(0.15f)
            val ripple = 0.55f + 0.45f * abs(sin(idx * 1.35)).toFloat()
            (env * ripple).coerceIn(0.1f, 1f)
        }
    }
}
