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
import androidx.core.content.res.ResourcesCompat
import com.example.R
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
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Core engine for WeAnimate Text Studio:
 * - Real bundled Google Fonts via ResourcesCompat (plus safe fallbacks for headless tests)
 * - Rich canvas typography rendering (22 fonts, 13 styles, 16 effects, rotation, spacing, multi-line)
 * - 17 kinetic frame-by-frame text animation generators
 * - Real Android TextToSpeech synthesis to WAV for frame SFX or main audio track
 */
object TextStudioEngine {

    private val customTypefaces = ConcurrentHashMap<TextFontFamily, Typeface>()

    fun fontResourceId(font: TextFontFamily): Int? = when (font) {
        TextFontFamily.BANGERS -> R.font.bangers
        TextFontFamily.LUCKIEST_GUY -> R.font.luckiest_guy
        TextFontFamily.FREDOKA -> R.font.fredoka
        TextFontFamily.BEBAS_NEUE -> R.font.bebas_neue
        TextFontFamily.ANTON -> R.font.anton
        TextFontFamily.PERMANENT_MARKER -> R.font.permanent_marker
        TextFontFamily.PACIFICO -> R.font.pacifico
        TextFontFamily.LOBSTER -> R.font.lobster
        TextFontFamily.RIGHTEOUS -> R.font.righteous
        TextFontFamily.ORBITRON -> R.font.orbitron
        TextFontFamily.PRESS_START_2P -> R.font.press_start_2p
        TextFontFamily.VT323 -> R.font.vt323
        TextFontFamily.CREEPSTER -> R.font.creepster
        TextFontFamily.CAVEAT -> R.font.caveat
        TextFontFamily.PLAYFAIR_DISPLAY -> R.font.playfair_display
        TextFontFamily.CINZEL -> R.font.cinzel
        else -> null
    }

    fun initFonts(context: Context) {
        val appCtx = context.applicationContext
        TextFontFamily.entries.forEach { font ->
            val resId = fontResourceId(font) ?: return@forEach
            if (!customTypefaces.containsKey(font)) {
                runCatching { ResourcesCompat.getFont(appCtx, resId) }.getOrNull()?.let { tf ->
                    customTypefaces[font] = tf
                }
            }
        }
    }

    fun resolveTypeface(font: TextFontFamily, style: TextStylePreset): Typeface {
        val tfStyle = when (style) {
            TextStylePreset.BOLD,
            TextStylePreset.NEON,
            TextStylePreset.BOXED,
            TextStylePreset.UPPER_CAPS,
            TextStylePreset.UNDERLINE,
            TextStylePreset.STRIKETHROUGH,
            TextStylePreset.HIGHLIGHT,
            TextStylePreset.PILL_TAG,
            TextStylePreset.SHADOW_BOX -> Typeface.BOLD
            TextStylePreset.ITALIC -> Typeface.ITALIC
            TextStylePreset.BOLD_ITALIC -> Typeface.BOLD_ITALIC
            TextStylePreset.PLAIN, TextStylePreset.OUTLINE -> Typeface.NORMAL
        }
        val bundled = customTypefaces[font]
        if (bundled != null) {
            return if (tfStyle == Typeface.NORMAL) bundled else Typeface.create(bundled, tfStyle)
        }
        val baseFamily = when (font) {
            TextFontFamily.SANS,
            TextFontFamily.FREDOKA,
            TextFontFamily.ORBITRON,
            TextFontFamily.RIGHTEOUS -> Typeface.SANS_SERIF
            TextFontFamily.SERIF,
            TextFontFamily.PLAYFAIR_DISPLAY,
            TextFontFamily.CINZEL -> Typeface.SERIF
            TextFontFamily.MONO,
            TextFontFamily.PRESS_START_2P,
            TextFontFamily.VT323 -> Typeface.MONOSPACE
            TextFontFamily.ROUNDED,
            TextFontFamily.LUCKIEST_GUY -> Typeface.create("sans-serif-medium", tfStyle)
            TextFontFamily.CONDENSED,
            TextFontFamily.BEBAS_NEUE,
            TextFontFamily.ANTON,
            TextFontFamily.BANGERS -> Typeface.create("sans-serif-condensed", tfStyle)
            TextFontFamily.CURSIVE,
            TextFontFamily.PACIFICO,
            TextFontFamily.LOBSTER,
            TextFontFamily.CAVEAT,
            TextFontFamily.PERMANENT_MARKER,
            TextFontFamily.CREEPSTER -> Typeface.create("cursive", tfStyle)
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
        val displayText = if (el.textStyle == TextStylePreset.UPPER_CAPS) rawText.uppercase(Locale.getDefault()) else rawText
        val pt = el.points.first()
        val lines = displayText.split('\n')
        val fontSizePx = (el.textSizeNorm * baseScale).coerceAtLeast(10f)
        val alphaInt = (el.opacity.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        val cx = pt.x * width
        val cy = pt.y * height
        val lineHeight = fontSizePx * 1.18f
        val startY = cy - ((lines.size - 1) * lineHeight) * 0.5f
        val tf = resolveTypeface(el.textFont, el.textStyle)
        val primaryColor = el.colorArgb.toInt()
        val fxColor = (el.textEffectColorArgb ?: defaultEffectColor(el.textEffect, el.colorArgb)).toInt()
        val extraCapsSpacing = if (el.textStyle == TextStylePreset.UPPER_CAPS) 0.08f else 0f

        canvas.save()
        if (el.textRotationDeg != 0f) {
            canvas.rotate(el.textRotationDeg, cx, cy)
        }

        val measurePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = fontSizePx
            typeface = tf
            letterSpacing = (el.textLetterSpacing + extraCapsSpacing).coerceIn(-0.08f, 0.5f)
            textAlign = Paint.Align.CENTER
        }

        val maxLineW = lines.maxOfOrNull { measurePaint.measureText(it) } ?: fontSizePx
        val fm = measurePaint.fontMetrics

        // Optional backdrop shapes for boxed/pill/marker/comic-box styles
        when (el.textStyle) {
            TextStylePreset.BOXED -> {
                val padX = fontSizePx * 0.42f
                val padY = fontSizePx * 0.24f
                val boxRect = RectF(
                    cx - maxLineW * 0.5f - padX,
                    startY + fm.ascent - padY,
                    cx + maxLineW * 0.5f + padX,
                    startY + (lines.size - 1) * lineHeight + fm.descent + padY,
                )
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (el.textEffectColorArgb != null) fxColor else Color.argb(225, 18, 18, 28)
                    alpha = ((alphaInt / 255f) * Color.alpha(color)).roundToInt().coerceIn(0, 255)
                    style = Paint.Style.FILL
                }
                canvas.drawRoundRect(boxRect, fontSizePx * 0.24f, fontSizePx * 0.24f, bgPaint)
            }
            TextStylePreset.PILL_TAG -> {
                val padX = fontSizePx * 0.52f
                val padY = fontSizePx * 0.24f
                val boxRect = RectF(
                    cx - maxLineW * 0.5f - padX,
                    startY + fm.ascent - padY,
                    cx + maxLineW * 0.5f + padX,
                    startY + (lines.size - 1) * lineHeight + fm.descent + padY,
                )
                val radius = boxRect.height() * 0.5f
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(220, 20, 20, 32)
                    alpha = (alphaInt * 0.88f).roundToInt()
                    style = Paint.Style.FILL
                }
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = fxColor
                    alpha = alphaInt
                    style = Paint.Style.STROKE
                    strokeWidth = (fontSizePx * 0.08f).coerceAtLeast(2f)
                }
                canvas.drawRoundRect(boxRect, radius, radius, bgPaint)
                canvas.drawRoundRect(boxRect, radius, radius, borderPaint)
            }
            TextStylePreset.HIGHLIGHT -> {
                val padX = fontSizePx * 0.30f
                val hlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (el.textEffectColorArgb != null) fxColor else Color.rgb(255, 209, 102)
                    alpha = (alphaInt * 0.82f).roundToInt()
                    style = Paint.Style.FILL
                }
                lines.forEachIndexed { i, line ->
                    val lw = measurePaint.measureText(line)
                    val ly = startY + i * lineHeight
                    val r = RectF(
                        cx - lw * 0.5f - padX,
                        ly + fm.ascent * 0.72f,
                        cx + lw * 0.5f + padX,
                        ly + fm.descent * 0.85f + fontSizePx * 0.06f,
                    )
                    canvas.save()
                    canvas.rotate(-1.5f, cx, ly)
                    canvas.drawRoundRect(r, fontSizePx * 0.14f, fontSizePx * 0.14f, hlPaint)
                    canvas.restore()
                }
            }
            TextStylePreset.SHADOW_BOX -> {
                val padX = fontSizePx * 0.44f
                val padY = fontSizePx * 0.24f
                val off = (fontSizePx * 0.14f).coerceAtLeast(3f)
                val boxRect = RectF(
                    cx - maxLineW * 0.5f - padX,
                    startY + fm.ascent - padY,
                    cx + maxLineW * 0.5f + padX,
                    startY + (lines.size - 1) * lineHeight + fm.descent + padY,
                )
                val shadowRect = RectF(boxRect.left + off, boxRect.top + off, boxRect.right + off, boxRect.bottom + off)
                val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLACK
                    alpha = alphaInt
                    style = Paint.Style.FILL
                }
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (el.textEffectColorArgb != null) fxColor else Color.rgb(255, 250, 224)
                    alpha = alphaInt
                    style = Paint.Style.FILL
                }
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLACK
                    alpha = alphaInt
                    style = Paint.Style.STROKE
                    strokeWidth = (fontSizePx * 0.09f).coerceAtLeast(2.5f)
                }
                val r = fontSizePx * 0.18f
                canvas.drawRoundRect(shadowRect, r, r, shadowPaint)
                canvas.drawRoundRect(boxRect, r, r, fillPaint)
                canvas.drawRoundRect(boxRect, r, r, borderPaint)
            }
            else -> Unit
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
            TextEffectKind.LONG_SHADOW -> {
                val steps = 8
                val maxOff = (fontSizePx * 0.18f).coerceAtLeast(6f)
                val sp = Paint(measurePaint).apply {
                    style = Paint.Style.FILL
                    color = fxColor
                }
                for (s in steps downTo 1) {
                    val frac = s.toFloat() / steps
                    sp.alpha = (alphaInt * (0.28f + 0.55f * (1f - frac))).roundToInt().coerceIn(0, 255)
                    val off = maxOff * frac
                    lines.forEachIndexed { i, line ->
                        canvas.drawText(line, cx + off, startY + i * lineHeight + off, sp)
                    }
                }
            }
            TextEffectKind.ECHO -> {
                val stepOff = (fontSizePx * 0.18f).coerceAtLeast(5f)
                val ep = Paint(measurePaint).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (fontSizePx * 0.045f).coerceAtLeast(1.5f)
                    color = fxColor
                }
                for (k in 3 downTo 1) {
                    ep.alpha = (alphaInt * (0.62f - k * 0.16f)).roundToInt().coerceIn(15, 255)
                    lines.forEachIndexed { i, line ->
                        canvas.drawText(line, cx + stepOff * k, startY + i * lineHeight - stepOff * 0.35f * k, ep)
                    }
                }
            }
            TextEffectKind.GLITCH -> {
                val shift = (fontSizePx * 0.085f).coerceAtLeast(2.5f)
                val cyanP = Paint(measurePaint).apply {
                    style = Paint.Style.FILL
                    color = Color.rgb(0, 240, 255)
                    alpha = (alphaInt * 0.88f).roundToInt()
                }
                val magP = Paint(measurePaint).apply {
                    style = Paint.Style.FILL
                    color = Color.rgb(255, 0, 120)
                    alpha = (alphaInt * 0.88f).roundToInt()
                }
                lines.forEachIndexed { i, line ->
                    val ly = startY + i * lineHeight
                    canvas.drawText(line, cx - shift, ly - shift * 0.25f, cyanP)
                    canvas.drawText(line, cx + shift, ly + shift * 0.25f, magP)
                }
            }
            TextEffectKind.GLOW -> {
                val gp = Paint(measurePaint).apply {
                    style = Paint.Style.FILL
                    color = fxColor
                    alpha = (alphaInt * 0.88f).roundToInt()
                    maskFilter = BlurMaskFilter((fontSizePx * 0.24f).coerceAtLeast(4f), BlurMaskFilter.Blur.NORMAL)
                }
                lines.forEachIndexed { i, line -> canvas.drawText(line, cx, startY + i * lineHeight, gp) }
            }
            TextEffectKind.FIRE -> {
                val gp = Paint(measurePaint).apply {
                    style = Paint.Style.FILL
                    color = Color.rgb(255, 92, 0)
                    alpha = (alphaInt * 0.85f).roundToInt()
                    maskFilter = BlurMaskFilter((fontSizePx * 0.22f).coerceAtLeast(4f), BlurMaskFilter.Blur.NORMAL)
                }
                lines.forEachIndexed { i, line -> canvas.drawText(line, cx, startY + i * lineHeight - fontSizePx * 0.04f, gp) }
            }
            TextEffectKind.ICE -> {
                val gp = Paint(measurePaint).apply {
                    style = Paint.Style.FILL
                    color = Color.rgb(0, 212, 255)
                    alpha = (alphaInt * 0.80f).roundToInt()
                    maskFilter = BlurMaskFilter((fontSizePx * 0.20f).coerceAtLeast(4f), BlurMaskFilter.Blur.NORMAL)
                }
                lines.forEachIndexed { i, line -> canvas.drawText(line, cx, startY + i * lineHeight, gp) }
            }
            TextEffectKind.RETRO_WAVE -> {
                val gp = Paint(measurePaint).apply {
                    style = Paint.Style.FILL
                    color = Color.rgb(255, 31, 160)
                    alpha = (alphaInt * 0.90f).roundToInt()
                    maskFilter = BlurMaskFilter((fontSizePx * 0.26f).coerceAtLeast(5f), BlurMaskFilter.Blur.NORMAL)
                }
                val op = Paint(measurePaint).apply {
                    style = Paint.Style.STROKE
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = (fontSizePx * 0.09f).coerceAtLeast(2f)
                    color = Color.rgb(30, 0, 56)
                    alpha = alphaInt
                }
                lines.forEachIndexed { i, line ->
                    val ly = startY + i * lineHeight
                    canvas.drawText(line, cx, ly, gp)
                    canvas.drawText(line, cx, ly, op)
                }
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
            TextEffectKind.DOUBLE_OUTLINE -> {
                val outerP = Paint(measurePaint).apply {
                    style = Paint.Style.STROKE
                    strokeJoin = Paint.Join.ROUND
                    strokeCap = Paint.Cap.ROUND
                    strokeWidth = (fontSizePx * 0.24f).coerceAtLeast(4.5f)
                    color = fxColor
                    alpha = alphaInt
                }
                val innerP = Paint(measurePaint).apply {
                    style = Paint.Style.STROKE
                    strokeJoin = Paint.Join.ROUND
                    strokeCap = Paint.Cap.ROUND
                    strokeWidth = (fontSizePx * 0.11f).coerceAtLeast(2.2f)
                    color = Color.rgb(12, 12, 20)
                    alpha = alphaInt
                }
                lines.forEachIndexed { i, line ->
                    val ly = startY + i * lineHeight
                    canvas.drawText(line, cx, ly, outerP)
                    canvas.drawText(line, cx, ly, innerP)
                }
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
        val topY = startY - fontSizePx * 0.92f
        val botY = startY + (lines.size - 1) * lineHeight + fontSizePx * 0.24f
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
                            0f, topY, 0f, botY,
                            primaryColor, fxColor, Shader.TileMode.CLAMP,
                        )
                    }
                    TextEffectKind.FIRE -> {
                        shader = LinearGradient(
                            0f, topY, 0f, botY,
                            intArrayOf(
                                Color.rgb(255, 250, 160),
                                Color.rgb(255, 190, 0),
                                Color.rgb(255, 84, 0),
                                Color.rgb(210, 0, 40),
                            ),
                            floatArrayOf(0f, 0.35f, 0.72f, 1f),
                            Shader.TileMode.CLAMP,
                        )
                    }
                    TextEffectKind.ICE -> {
                        shader = LinearGradient(
                            0f, topY, 0f, botY,
                            intArrayOf(
                                Color.WHITE,
                                Color.rgb(190, 245, 255),
                                Color.rgb(0, 196, 255),
                                Color.rgb(0, 100, 220),
                            ),
                            floatArrayOf(0f, 0.32f, 0.68f, 1f),
                            Shader.TileMode.CLAMP,
                        )
                    }
                    TextEffectKind.GOLD -> {
                        shader = LinearGradient(
                            0f, topY, 0f, botY,
                            intArrayOf(
                                Color.rgb(255, 248, 196),
                                Color.rgb(255, 209, 64),
                                Color.rgb(168, 104, 14),
                                Color.rgb(255, 232, 130),
                            ),
                            floatArrayOf(0f, 0.42f, 0.58f, 1f),
                            Shader.TileMode.CLAMP,
                        )
                    }
                    TextEffectKind.CHROME -> {
                        shader = LinearGradient(
                            0f, topY, 0f, botY,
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
                    TextEffectKind.RAINBOW -> {
                        val halfW = (maxLineW * 0.5f).coerceAtLeast(fontSizePx)
                        shader = LinearGradient(
                            cx - halfW, topY, cx + halfW, topY,
                            intArrayOf(
                                Color.rgb(255, 56, 100),
                                Color.rgb(255, 196, 0),
                                Color.rgb(6, 214, 160),
                                Color.rgb(0, 196, 255),
                                Color.rgb(155, 92, 246),
                            ),
                            null,
                            Shader.TileMode.CLAMP,
                        )
                    }
                    TextEffectKind.RETRO_WAVE -> {
                        shader = LinearGradient(
                            0f, topY, 0f, botY,
                            intArrayOf(
                                Color.rgb(255, 240, 120),
                                Color.rgb(255, 110, 60),
                                Color.rgb(255, 31, 140),
                                Color.rgb(120, 30, 220),
                            ),
                            floatArrayOf(0f, 0.4f, 0.72f, 1f),
                            Shader.TileMode.CLAMP,
                        )
                    }
                    else -> Unit
                }
            }
        }
        lines.forEachIndexed { i, line -> canvas.drawText(line, cx, startY + i * lineHeight, fgPaint) }

        // Optional underline / strikethrough decoration passes
        if (el.textStyle == TextStylePreset.UNDERLINE || el.textStyle == TextStylePreset.STRIKETHROUGH) {
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (el.textEffectColorArgb != null) fxColor else primaryColor
                alpha = alphaInt
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = (fontSizePx * 0.085f).coerceAtLeast(2f)
            }
            lines.forEachIndexed { i, line ->
                val lw = measurePaint.measureText(line)
                val ly = startY + i * lineHeight
                val decY = if (el.textStyle == TextStylePreset.UNDERLINE) {
                    ly + fontSizePx * 0.14f
                } else {
                    ly - fontSizePx * 0.30f
                }
                canvas.drawLine(cx - lw * 0.52f, decY, cx + lw * 0.52f, decY, linePaint)
            }
        }

        canvas.restore()
    }

    private fun defaultEffectColor(effect: TextEffectKind, primaryArgb: Long): Long = when (effect) {
        TextEffectKind.SHADOW -> 0xFF0A0A12
        TextEffectKind.LONG_SHADOW -> 0xFF1A1030
        TextEffectKind.GLOW -> primaryArgb
        TextEffectKind.OUTLINE -> 0xFF0A0A12
        TextEffectKind.DOUBLE_OUTLINE -> 0xFF00D4FF
        TextEffectKind.GRADIENT -> 0xFF00D4FF
        TextEffectKind.FIRE -> 0xFFFF5500
        TextEffectKind.ICE -> 0xFF00D4FF
        TextEffectKind.GOLD -> 0xFFFFD166
        TextEffectKind.CHROME -> 0xFFFFFFFF
        TextEffectKind.RAINBOW -> 0xFF00D4FF
        TextEffectKind.RETRO_WAVE -> 0xFFFF1F8C
        TextEffectKind.COMIC_POP -> 0xFFFFD166
        TextEffectKind.GLITCH -> 0xFF00F0FF
        TextEffectKind.ECHO -> primaryArgb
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
            TextAnimationKind.SLIDE_DOWN -> {
                val easeOut = 1f - (1f - t) * (1f - t)
                val yOffset = -(1f - easeOut) * 0.22f
                base.copy(
                    id = baseId,
                    points = listOf(NormalizedPoint(pt.x, (pt.y + yOffset).coerceIn(0.08f, 0.92f))),
                    opacity = (base.opacity * (0.25f + 0.75f * easeOut)).coerceIn(0.1f, 1f),
                    textAnimation = animation,
                )
            }
            TextAnimationKind.SLIDE_LEFT -> {
                val easeOut = 1f - (1f - t) * (1f - t)
                val xOffset = (1f - easeOut) * 0.28f
                base.copy(
                    id = baseId,
                    points = listOf(NormalizedPoint((pt.x + xOffset).coerceIn(0.06f, 0.94f), pt.y)),
                    opacity = (base.opacity * (0.25f + 0.75f * easeOut)).coerceIn(0.1f, 1f),
                    textAnimation = animation,
                )
            }
            TextAnimationKind.SLIDE_RIGHT -> {
                val easeOut = 1f - (1f - t) * (1f - t)
                val xOffset = -(1f - easeOut) * 0.28f
                base.copy(
                    id = baseId,
                    points = listOf(NormalizedPoint((pt.x + xOffset).coerceIn(0.06f, 0.94f), pt.y)),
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
            TextAnimationKind.DROP_SLAM -> {
                val yOffset: Float
                val scale: Float
                when {
                    t < 0.45f -> {
                        val p = t / 0.45f
                        val accel = p * p
                        yOffset = -(1f - accel) * 0.28f
                        scale = 1.45f - 0.30f * accel
                    }
                    t < 0.68f -> {
                        val p = (t - 0.45f) / 0.23f
                        yOffset = sin(p * PI).toFloat() * 0.04f
                        scale = 1.15f - sin(p * PI).toFloat() * 0.22f
                    }
                    else -> {
                        val p = (t - 0.68f) / 0.32f
                        yOffset = 0f
                        scale = 0.95f + 0.05f * p
                    }
                }
                base.copy(
                    id = baseId,
                    points = listOf(NormalizedPoint(pt.x, (pt.y + yOffset).coerceIn(0.08f, 0.92f))),
                    textSizeNorm = (base.textSizeNorm * scale).coerceIn(0.03f, 0.28f),
                    textAnimation = animation,
                )
            }
            TextAnimationKind.SPIN_IN -> {
                val easeOut = 1f - (1f - t) * (1f - t) * (1f - t)
                val angle = (1f - easeOut) * -180f
                val scale = 0.28f + 0.72f * easeOut
                base.copy(
                    id = baseId,
                    textSizeNorm = (base.textSizeNorm * scale).coerceIn(0.03f, 0.28f),
                    textRotationDeg = base.textRotationDeg + angle,
                    opacity = (base.opacity * (0.25f + 0.75f * easeOut)).coerceIn(0.1f, 1f),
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
            TextAnimationKind.SWING -> {
                val decay = (1f - t).coerceAtLeast(0f)
                val angle = (sin(t * PI * 3.0) * 20.0 * decay).toFloat()
                base.copy(
                    id = baseId,
                    textRotationDeg = base.textRotationDeg + angle,
                    textAnimation = animation,
                )
            }
            TextAnimationKind.SHAKE -> {
                val env = (1f - t * 0.35f).coerceIn(0.2f, 1f)
                val dx = (sin(t * PI * 10.0) * 0.032 * env).toFloat()
                val dy = (cos(t * PI * 14.0) * 0.018 * env).toFloat()
                val rot = (sin(t * PI * 8.0) * 4.5 * env).toFloat()
                base.copy(
                    id = baseId,
                    points = listOf(
                        NormalizedPoint(
                            (pt.x + dx).coerceIn(0.06f, 0.94f),
                            (pt.y + dy).coerceIn(0.08f, 0.92f),
                        ),
                    ),
                    textRotationDeg = base.textRotationDeg + rot,
                    textAnimation = animation,
                )
            }
            TextAnimationKind.PULSE -> {
                val beat = abs(sin(t * PI * 2.0)).toFloat()
                val scale = 0.88f + beat * 0.28f
                base.copy(
                    id = baseId,
                    textSizeNorm = (base.textSizeNorm * scale).coerceIn(0.03f, 0.28f),
                    textAnimation = animation,
                )
            }
            TextAnimationKind.ELASTIC -> {
                val decay = (1f - t).coerceAtLeast(0f)
                val spacingBoost = (cos(t * PI * 3.0) * 0.16 * decay).toFloat()
                val scale = 1f - (cos(t * PI * 3.0) * 0.28 * decay).toFloat()
                base.copy(
                    id = baseId,
                    textLetterSpacing = (base.textLetterSpacing + spacingBoost).coerceIn(-0.04f, 0.32f),
                    textSizeNorm = (base.textSizeNorm * scale).coerceIn(0.03f, 0.28f),
                    textAnimation = animation,
                )
            }
            TextAnimationKind.FLICKER -> {
                val blink = when {
                    t < 0.14f -> 0.15f
                    t < 0.24f -> 0.95f
                    t < 0.34f -> 0.12f
                    t < 0.48f -> 1f
                    t < 0.56f -> 0.25f
                    t < 0.68f -> 0.98f
                    t < 0.74f -> 0.55f
                    else -> 1f
                }
                base.copy(
                    id = baseId,
                    opacity = (base.opacity * blink).coerceIn(0.08f, 1f),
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
