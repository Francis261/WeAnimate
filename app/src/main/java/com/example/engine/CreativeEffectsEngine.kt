package com.example.engine

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.example.data.model.DispersionStyle
import com.example.data.model.EnhancePreset
import com.example.data.model.KeyframeEasing
import com.example.data.model.LayerData
import com.example.data.model.LayerEffectConfig
import com.example.data.model.LayerEffectKeyframe
import com.example.data.model.NormalizedPoint
import com.example.data.model.ReflectionMode
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random

data class EffectiveAdjust(
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val clarity: Float = 0f,
    val saturation: Float = 1f,
    val shadows: Float = 0f,
    val highlights: Float = 0f,
    val temperature: Float = 0f,
    val hueShiftDeg: Float = 0f,
    val vignette: Float = 0f,
    val glowRadius: Float = 0f,
    val autoLevelsStrength: Float = 0f,
) {
    val hasColorMatrix: Boolean
        get() = abs(brightness) > 0.05f ||
            abs(contrast - 1f) > 0.005f ||
            abs(saturation - 1f) > 0.005f ||
            abs(temperature) > 0.05f ||
            abs(hueShiftDeg) > 0.05f

    val hasPixelTonePass: Boolean
        get() = abs(clarity) > 0.5f ||
            abs(shadows) > 0.5f ||
            abs(highlights) > 0.5f ||
            autoLevelsStrength > 0.01f
}

data class DispersionParticle(
    val xNorm: Float,
    val yNorm: Float,
    val sizeNorm: Float,
    val rotationDeg: Float,
    val alpha: Float,
    val colorArgb: Long,
    val style: DispersionStyle,
)

/**
 * Pure math + Android Bitmap engine for non-destructive Adjust, Enhance,
 * Perspective Warp, Dispersion, Reflection, Vignette, Chromatic Shift, and Pixelate.
 */
object CreativeEffectsEngine {

    /**
     * Resolves the effective [LayerEffectConfig] for [layer] at [frameIndex].
     * When [layer.effectKeyframes] is empty, returns [layer.effects] unchanged.
     */
    fun resolveLayerEffectsAtFrame(layer: LayerData, frameIndex: Int): LayerEffectConfig {
        val keys = layer.effectKeyframes
        if (keys.isEmpty()) return layer.effects
        val sorted = keys.sortedBy { it.frameIndex }
        if (frameIndex <= sorted.first().frameIndex) return sorted.first().effects
        if (frameIndex >= sorted.last().frameIndex) return sorted.last().effects
        for (i in 0 until sorted.lastIndex) {
            val k0 = sorted[i]
            val k1 = sorted[i + 1]
            if (frameIndex == k0.frameIndex) return k0.effects
            if (frameIndex == k1.frameIndex) return k1.effects
            if (frameIndex in k0.frameIndex..k1.frameIndex) {
                val span = (k1.frameIndex - k0.frameIndex).coerceAtLeast(1)
                val t = (frameIndex - k0.frameIndex).toFloat() / span.toFloat()
                return interpolateEffects(k0.effects, k1.effects, t, k1.easing)
            }
        }
        return layer.effects
    }

    /**
     * Smoothly interpolates all numeric FX parameters between [a] and [b].
     * Discrete enums and tint colors switch cleanly at the midpoint (or stay active if only one side enables them).
     */
    fun interpolateEffects(
        a: LayerEffectConfig,
        b: LayerEffectConfig,
        tRaw: Float,
        easing: KeyframeEasing = KeyframeEasing.SMOOTH,
    ): LayerEffectConfig {
        val tClamped = tRaw.coerceIn(0f, 1f)
        val t = applyFxEasing(tClamped, easing)
        fun lerp(x: Float, y: Float): Float = x + (y - x) * t
        val takeB = tClamped >= 0.5f

        val enhancePreset = when {
            a.enhancePreset == b.enhancePreset -> a.enhancePreset
            a.enhancePreset == EnhancePreset.NONE -> b.enhancePreset
            b.enhancePreset == EnhancePreset.NONE -> a.enhancePreset
            else -> if (takeB) b.enhancePreset else a.enhancePreset
        }
        val enhanceStrengthA = if (a.enhancePreset == EnhancePreset.NONE) 0f else a.enhanceStrength
        val enhanceStrengthB = if (b.enhancePreset == EnhancePreset.NONE) 0f else b.enhanceStrength

        val reflectionMode = when {
            a.reflectionMode == b.reflectionMode -> a.reflectionMode
            a.reflectionMode == ReflectionMode.OFF -> b.reflectionMode
            b.reflectionMode == ReflectionMode.OFF -> a.reflectionMode
            else -> if (takeB) b.reflectionMode else a.reflectionMode
        }
        val refOpA = if (a.reflectionMode == ReflectionMode.OFF) 0f else a.reflectionOpacity
        val refOpB = if (b.reflectionMode == ReflectionMode.OFF) 0f else b.reflectionOpacity

        return LayerEffectConfig(
            brightness = lerp(a.brightness, b.brightness),
            contrast = lerp(a.contrast, b.contrast),
            clarity = lerp(a.clarity, b.clarity),
            saturation = lerp(a.saturation, b.saturation),
            shadows = lerp(a.shadows, b.shadows),
            highlights = lerp(a.highlights, b.highlights),
            temperature = lerp(a.temperature, b.temperature),
            hueShiftDeg = lerp(a.hueShiftDeg, b.hueShiftDeg),
            enhancePreset = enhancePreset,
            enhanceStrength = lerp(enhanceStrengthA, enhanceStrengthB).coerceIn(0f, 1f),
            glowRadius = lerp(a.glowRadius, b.glowRadius),
            glowColorArgb = if (takeB) b.glowColorArgb else a.glowColorArgb,
            shadowOffsetX = lerp(a.shadowOffsetX, b.shadowOffsetX),
            shadowOffsetY = lerp(a.shadowOffsetY, b.shadowOffsetY),
            shadowBlur = lerp(a.shadowBlur, b.shadowBlur),
            shadowColorArgb = if (takeB) b.shadowColorArgb else a.shadowColorArgb,
            perspectiveTiltX = lerp(a.perspectiveTiltX, b.perspectiveTiltX),
            perspectiveTiltY = lerp(a.perspectiveTiltY, b.perspectiveTiltY),
            skewXDeg = lerp(a.skewXDeg, b.skewXDeg),
            skewYDeg = lerp(a.skewYDeg, b.skewYDeg),
            dispersionAmount = lerp(a.dispersionAmount, b.dispersionAmount),
            dispersionSpread = lerp(a.dispersionSpread, b.dispersionSpread),
            dispersionAngleDeg = lerp(a.dispersionAngleDeg, b.dispersionAngleDeg),
            dispersionSize = lerp(a.dispersionSize, b.dispersionSize),
            dispersionStyle = if (takeB) b.dispersionStyle else a.dispersionStyle,
            reflectionMode = reflectionMode,
            reflectionOpacity = lerp(refOpA, refOpB).coerceIn(0f, 1f),
            reflectionFade = lerp(a.reflectionFade, b.reflectionFade),
            reflectionGap = lerp(a.reflectionGap, b.reflectionGap),
            reflectionBlur = lerp(a.reflectionBlur, b.reflectionBlur),
            reflectionRipple = lerp(a.reflectionRipple, b.reflectionRipple),
            vignette = lerp(a.vignette, b.vignette),
            chromaticShift = lerp(a.chromaticShift, b.chromaticShift),
            pixelate = lerp(a.pixelate, b.pixelate),
        )
    }

    private fun applyFxEasing(t: Float, easing: KeyframeEasing): Float = when (easing) {
        KeyframeEasing.LINEAR -> t
        KeyframeEasing.SMOOTH -> t * t * (3f - 2f * t)
        KeyframeEasing.BOUNCE -> {
            val overshoot = 1.70158f
            val p = t - 1f
            1f + p * p * ((overshoot + 1f) * p + overshoot)
        }
        KeyframeEasing.HOLD -> if (t < 1f) 0f else 1f
    }

    fun upsertFxKeyframe(
        existing: List<LayerEffectKeyframe>,
        frameIndex: Int,
        effects: LayerEffectConfig,
        easing: KeyframeEasing = KeyframeEasing.SMOOTH,
    ): List<LayerEffectKeyframe> {
        val f = frameIndex.coerceAtLeast(0)
        return (existing.filterNot { it.frameIndex == f } + LayerEffectKeyframe(f, effects, easing))
            .sortedBy { it.frameIndex }
    }

    fun removeFxKeyframe(
        existing: List<LayerEffectKeyframe>,
        frameIndex: Int,
    ): List<LayerEffectKeyframe> = existing.filterNot { it.frameIndex == frameIndex }.sortedBy { it.frameIndex }

    /**
     * Converts 4 dragged normalized corner points [TL, TR, BR, BL] into approximate
     * (tiltX, tiltY, skewXDeg, skewYDeg) so the interactive corner handles keep
     * the live Perspective shader & sliders smoothly synchronized.
     */
    fun estimateTiltSkewFromCorners(corners: List<NormalizedPoint>): FloatArray {
        if (corners.size < 4) return floatArrayOf(0f, 0f, 0f, 0f)
        val tl = corners[0]; val tr = corners[1]; val br = corners[2]; val bl = corners[3]
        val topW = (tr.x - tl.x).coerceAtLeast(0.08f)
        val botW = (br.x - bl.x).coerceAtLeast(0.08f)
        val leftH = (bl.y - tl.y).coerceAtLeast(0.08f)
        val rightH = (br.y - tr.y).coerceAtLeast(0.08f)

        val tiltX = ((botW - topW) / 0.56f).coerceIn(-1f, 1f)
        val tiltY = ((rightH - leftH) / 0.56f).coerceIn(-1f, 1f)
        val topMidX = (tl.x + tr.x) * 0.5f
        val botMidX = (bl.x + br.x) * 0.5f
        val leftMidY = (tl.y + bl.y) * 0.5f
        val rightMidY = (tr.y + br.y) * 0.5f

        val skewXDeg = (Math.toDegrees(kotlin.math.atan(((botMidX - topMidX) / 0.28f).toDouble())).toFloat()).coerceIn(-45f, 45f)
        val skewYDeg = (Math.toDegrees(kotlin.math.atan(((rightMidY - leftMidY) / 0.28f).toDouble())).toFloat()).coerceIn(-45f, 45f)
        return floatArrayOf(tiltX, tiltY, skewXDeg, skewYDeg)
    }

    /**
     * Exact freeform 4-corner bilinear warp for baking arbitrary corner handles onto vector points.
     * [cornersNorm] order: [TL, TR, BR, BL] in normalized 0..1 coordinates representing the warped quad.
     */
    fun warpPointsFromCorners(
        points: List<NormalizedPoint>,
        boundsLeft: Float,
        boundsTop: Float,
        boundsRight: Float,
        boundsBottom: Float,
        cornersNorm: List<NormalizedPoint>,
    ): List<NormalizedPoint> {
        if (cornersNorm.size < 4) return points
        val bw = (boundsRight - boundsLeft).coerceAtLeast(0.02f)
        val bh = (boundsBottom - boundsTop).coerceAtLeast(0.02f)
        val tl = cornersNorm[0]; val tr = cornersNorm[1]; val br = cornersNorm[2]; val bl = cornersNorm[3]
        return points.map { pt ->
            val u = ((pt.x - boundsLeft) / bw).coerceIn(-0.5f, 1.5f)
            val v = ((pt.y - boundsTop) / bh).coerceIn(-0.5f, 1.5f)
            val topX = boundsLeft + (tl.x + (tr.x - tl.x) * u) * bw
            val topY = boundsTop + (tl.y + (tr.y - tl.y) * u) * bh
            val botX = boundsLeft + (bl.x + (br.x - bl.x) * u) * bw
            val botY = boundsTop + (bl.y + (br.y - bl.y) * u) * bh
            NormalizedPoint(
                x = (topX + (botX - topX) * v).coerceIn(0f, 1f),
                y = (topY + (botY - topY) * v).coerceIn(0f, 1f),
                pressure = pt.pressure,
            )
        }
    }

    /**
     * Combines manual Adjust sliders with the selected [EnhancePreset] scaled by [fx.enhanceStrength].
     */
    fun resolveEffectiveAdjust(fx: LayerEffectConfig): EffectiveAdjust {
        val s = if (fx.enhancePreset == EnhancePreset.NONE) 0f else fx.enhanceStrength.coerceIn(0f, 1f)
        var br = fx.brightness
        var ct = fx.contrast
        var cl = fx.clarity
        var sa = fx.saturation
        var sh = fx.shadows
        var hi = fx.highlights
        var tp = fx.temperature
        var hu = fx.hueShiftDeg
        var vig = fx.vignette
        var glow = fx.glowRadius
        var autoLvl = 0f

        if (s > 0.001f) {
            when (fx.enhancePreset) {
                EnhancePreset.NONE -> {}
                EnhancePreset.AUTO -> {
                    br += 6f * s
                    ct += 0.14f * s
                    cl += 26f * s
                    sa += 0.16f * s
                    sh += 22f * s
                    hi -= 12f * s
                    autoLvl = 0.65f * s
                }
                EnhancePreset.VIVID -> {
                    ct += 0.18f * s
                    cl += 22f * s
                    sa += 0.55f * s
                    hi += 8f * s
                }
                EnhancePreset.CRISP_INK -> {
                    ct += 0.42f * s
                    cl += 58f * s
                    sh -= 18f * s
                    hi += 14f * s
                }
                EnhancePreset.CINEMA_WARM -> {
                    ct += 0.16f * s
                    sa += 0.12f * s
                    sh -= 10f * s
                    tp += 42f * s
                    vig = max(vig, 0.28f * s)
                }
                EnhancePreset.COOL_NIGHT -> {
                    br -= 12f * s
                    ct += 0.22f * s
                    sa -= 0.12f * s
                    sh -= 14f * s
                    tp -= 46f * s
                    vig = max(vig, 0.34f * s)
                }
                EnhancePreset.SOFT_GLOW -> {
                    br += 10f * s
                    ct -= 0.08f * s
                    cl -= 18f * s
                    sa += 0.10f * s
                    hi += 18f * s
                    glow = max(glow, 10f * s)
                }
                EnhancePreset.NOIR -> {
                    ct += 0.38f * s
                    cl += 35f * s
                    sa *= (1f - s)
                    sh -= 12f * s
                    vig = max(vig, 0.38f * s)
                }
                EnhancePreset.FADE_FILM -> {
                    br += 14f * s
                    ct -= 0.18f * s
                    sa -= 0.24f * s
                    sh += 30f * s
                    hi -= 18f * s
                    tp += 12f * s
                }
            }
        }

        return EffectiveAdjust(
            brightness = br.coerceIn(-120f, 120f),
            contrast = ct.coerceIn(0.2f, 2.4f),
            clarity = cl.coerceIn(-100f, 100f),
            saturation = sa.coerceIn(0f, 2.5f),
            shadows = sh.coerceIn(-100f, 100f),
            highlights = hi.coerceIn(-100f, 100f),
            temperature = tp.coerceIn(-100f, 100f),
            hueShiftDeg = hu.coerceIn(-180f, 180f),
            vignette = vig.coerceIn(0f, 1f),
            glowRadius = glow.coerceIn(0f, 24f),
            autoLevelsStrength = autoLvl.coerceIn(0f, 1f),
        )
    }

    /**
     * Pure-Kotlin check for whether any offscreen bitmap pass is required.
     */
    fun needsBitmapPipeline(fx: LayerEffectConfig): Boolean {
        val eff = resolveEffectiveAdjust(fx)
        return eff.hasPixelTonePass ||
            fx.hasPerspective ||
            fx.chromaticShift > 0.01f ||
            fx.pixelate > 0.01f ||
            eff.vignette > 0.01f
    }

    fun buildColorMatrixArray(eff: EffectiveAdjust): FloatArray {
        var m = identityMatrix()

        if (abs(eff.saturation - 1f) > 0.005f) {
            m = multiplyMatrices(saturationMatrix(eff.saturation), m)
        }

        if (abs(eff.hueShiftDeg) > 0.05f) {
            m = multiplyMatrices(hueMatrix(eff.hueShiftDeg), m)
        }

        if (abs(eff.temperature) > 0.05f) {
            val t = (eff.temperature / 100f).coerceIn(-1f, 1f)
            val rScale = (1f + 0.16f * t).coerceIn(0.6f, 1.4f)
            val gScale = (1f + 0.03f * t).coerceIn(0.8f, 1.2f)
            val bScale = (1f - 0.18f * t).coerceIn(0.6f, 1.4f)
            val tempMat = floatArrayOf(
                rScale, 0f, 0f, 0f, 8f * t,
                0f, gScale, 0f, 0f, 2f * t,
                0f, 0f, bScale, 0f, -8f * t,
                0f, 0f, 0f, 1f, 0f,
            )
            m = multiplyMatrices(tempMat, m)
        }

        val c = eff.contrast.coerceIn(0.2f, 2.4f)
        val tr = (-0.5f * c + 0.5f) * 255f + eff.brightness.coerceIn(-120f, 120f)
        val bc = floatArrayOf(
            c, 0f, 0f, 0f, tr,
            0f, c, 0f, 0f, tr,
            0f, 0f, c, 0f, tr,
            0f, 0f, 0f, 1f, 0f,
        )
        return multiplyMatrices(bc, m)
    }

    fun buildColorFilter(fx: LayerEffectConfig): ColorMatrixColorFilter {
        val eff = resolveEffectiveAdjust(fx)
        return ColorMatrixColorFilter(ColorMatrix(buildColorMatrixArray(eff)))
    }

    /**
     * Applies full Adjust + Enhance + Clarity + Shadows/Highlights + Chromatic Shift + Pixelate +
     * Vignette + Perspective to a bitmap (used by both MediaEditorDialog and CanvasRenderer).
     */
    fun processBitmap(
        src: Bitmap,
        fx: LayerEffectConfig,
        includeColorMatrix: Boolean = true,
        includePerspective: Boolean = true,
    ): Bitmap {
        if (src.width < 2 || src.height < 2) return src
        val eff = resolveEffectiveAdjust(fx)
        var cur = src

        if (includeColorMatrix && eff.hasColorMatrix) {
            val out = Bitmap.createBitmap(cur.width, cur.height, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix(buildColorMatrixArray(eff)))
            }
            c.drawBitmap(cur, 0f, 0f, p)
            cur = out
        }

        if (eff.hasPixelTonePass) {
            val toned = applyToneAndClarity(cur, eff)
            if (cur !== src) cur.recycle()
            cur = toned
        }

        if (fx.pixelate > 0.01f) {
            val pix = applyPixelate(cur, fx.pixelate)
            if (cur !== src) cur.recycle()
            cur = pix
        }

        if (fx.chromaticShift > 0.01f) {
            val chr = applyChromaticShift(cur, fx.chromaticShift)
            if (cur !== src) cur.recycle()
            cur = chr
        }

        if (includePerspective && fx.hasPerspective) {
            val warped = applyPerspectiveBitmap(cur, fx)
            if (cur !== src) cur.recycle()
            cur = warped
        }

        if (eff.vignette > 0.01f) {
            val vig = applyVignette(cur, eff.vignette)
            if (cur !== src) cur.recycle()
            cur = vig
        }

        return cur
    }

    /**
     * Real per-pixel Shadows recovery, Highlights control, Clarity (midtone unsharp contrast),
     * and optional Auto-Levels luminance stretch.
     */
    fun applyToneAndClarity(src: Bitmap, eff: EffectiveAdjust): Bitmap {
        val w = src.width
        val h = src.height
        val count = w * h
        val pixels = IntArray(count)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val shAmt = (eff.shadows / 100f).coerceIn(-1f, 1f)
        val hiAmt = (eff.highlights / 100f).coerceIn(-1f, 1f)
        val clAmt = (eff.clarity / 100f).coerceIn(-1f, 1f)
        val autoAmt = eff.autoLevelsStrength.coerceIn(0f, 1f)

        var minLum = 255
        var maxLum = 0
        if (autoAmt > 0.01f) {
            val hist = IntArray(256)
            var opaqueCount = 0
            for (i in 0 until count) {
                val p = pixels[i]
                if ((p ushr 24) < 16) continue
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val l = ((r * 77 + g * 150 + b * 29) shr 8).coerceIn(0, 255)
                hist[l]++
                opaqueCount++
            }
            if (opaqueCount > 32) {
                val loCut = (opaqueCount * 0.015f).toInt().coerceAtLeast(1)
                val hiCut = (opaqueCount * 0.985f).toInt().coerceAtLeast(loCut + 1)
                var acc = 0
                for (v in 0..255) {
                    acc += hist[v]
                    if (acc >= loCut) {
                        minLum = v
                        break
                    }
                }
                acc = 0
                for (v in 0..255) {
                    acc += hist[v]
                    if (acc >= hiCut) {
                        maxLum = v
                        break
                    }
                }
            }
        }
        val span = (maxLum - minLum).coerceAtLeast(1)
        val doAuto = autoAmt > 0.01f && span in 24..235

        // Build fast 256-entry luminance delta LUT for Shadows + Highlights
        val lut = FloatArray(256) { i ->
            val x = i / 255f
            val shWeight = (1f - x) * (1f - x) * 1.4f
            val hiWeight = x * x * 1.4f
            var delta = shAmt * shWeight * 68f + hiAmt * hiWeight * 68f
            if (doAuto) {
                val stretched = ((i - minLum).toFloat() / span * 255f).coerceIn(0f, 255f)
                delta += (stretched - i) * autoAmt * 0.65f
            }
            delta
        }

        // Apply LUT pass first
        if (abs(shAmt) > 0.005f || abs(hiAmt) > 0.005f || doAuto) {
            for (i in 0 until count) {
                val p = pixels[i]
                val a = p ushr 24
                if (a == 0) continue
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val lum = ((r * 77 + g * 150 + b * 29) shr 8).coerceIn(0, 255)
                val d = lut[lum]
                val nr = (r + d).roundToInt().coerceIn(0, 255)
                val ng = (g + d).roundToInt().coerceIn(0, 255)
                val nb = (b + d).roundToInt().coerceIn(0, 255)
                pixels[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }

        // Fast box-blur unsharp pass for Clarity (midtone edge punch / softness)
        if (abs(clAmt) > 0.01f && w >= 4 && h >= 4) {
            val out = IntArray(count)
            val rad = max(1, min(3, min(w, h) / 140))
            val gain = clAmt * 1.35f
            for (y in 0 until h) {
                val y0 = (y - rad).coerceAtLeast(0)
                val y1 = (y + rad).coerceAtMost(h - 1)
                for (x in 0 until w) {
                    val idx = y * w + x
                    val p = pixels[idx]
                    val a = p ushr 24
                    if (a == 0) {
                        out[idx] = p
                        continue
                    }
                    val x0 = (x - rad).coerceAtLeast(0)
                    val x1 = (x + rad).coerceAtMost(w - 1)
                    // 5-tap cross blur for ultra-fast real-time performance
                    val pL = pixels[y * w + x0]
                    val pR = pixels[y * w + x1]
                    val pU = pixels[y0 * w + x]
                    val pD = pixels[y1 * w + x]
                    val r = (p shr 16) and 0xFF
                    val g = (p shr 8) and 0xFF
                    val b = p and 0xFF
                    val br = (((pL shr 16) and 0xFF) + ((pR shr 16) and 0xFF) + ((pU shr 16) and 0xFF) + ((pD shr 16) and 0xFF)) * 0.25f
                    val bg = (((pL shr 8) and 0xFF) + ((pR shr 8) and 0xFF) + ((pU shr 8) and 0xFF) + ((pD shr 8) and 0xFF)) * 0.25f
                    val bb = ((pL and 0xFF) + (pR and 0xFF) + (pU and 0xFF) + (pD and 0xFF)) * 0.25f
                    val lum = ((r * 77 + g * 150 + b * 29) shr 8) / 255f
                    val midWeight = 1f - abs(lum - 0.5f) * 1.4f
                    val k = gain * midWeight.coerceIn(0.25f, 1f)
                    val nr = (r + (r - br) * k).roundToInt().coerceIn(0, 255)
                    val ng = (g + (g - bg) * k).roundToInt().coerceIn(0, 255)
                    val nb = (b + (b - bb) * k).roundToInt().coerceIn(0, 255)
                    out[idx] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
                }
            }
            val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            result.setPixels(out, 0, w, 0, 0, w, h)
            return result
        }

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(pixels, 0, w, 0, 0, w, h)
        return result
    }

    /**
     * Pure-Kotlin destination quad for projective perspective warp + skew.
     * Order: Top-Left, Top-Right, Bottom-Right, Bottom-Left.
     */
    fun computePerspectiveQuad(
        width: Float,
        height: Float,
        tiltX: Float,
        tiltY: Float,
        skewXDeg: Float,
        skewYDeg: Float,
    ): FloatArray {
        val tx = tiltX.coerceIn(-1f, 1f)
        val ty = tiltY.coerceIn(-1f, 1f)
        val insetTop = (if (tx > 0f) tx * 0.28f else 0f) * width
        val insetBot = (if (tx < 0f) -tx * 0.28f else 0f) * width
        val insetLeft = (if (ty > 0f) ty * 0.28f else 0f) * height
        val insetRight = (if (ty < 0f) -ty * 0.28f else 0f) * height

        val sx = tan(Math.toRadians(skewXDeg.coerceIn(-45f, 45f).toDouble())).toFloat() * height * 0.28f
        val sy = tan(Math.toRadians(skewYDeg.coerceIn(-45f, 45f).toDouble())).toFloat() * width * 0.28f

        return floatArrayOf(
            insetTop - sx * 0.5f, insetLeft - sy * 0.5f,
            width - insetTop - sx * 0.5f, insetRight + sy * 0.5f,
            width - insetBot + sx * 0.5f, height - insetRight + sy * 0.5f,
            insetBot + sx * 0.5f, height - insetLeft - sy * 0.5f,
        )
    }

    fun applyPerspectiveBitmap(src: Bitmap, fx: LayerEffectConfig): Bitmap {
        val w = src.width.toFloat()
        val h = src.height.toFloat()
        val srcQuad = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
        val dstQuad = computePerspectiveQuad(w, h, fx.perspectiveTiltX, fx.perspectiveTiltY, fx.skewXDeg, fx.skewYDeg)
        val matrix = Matrix()
        matrix.setPolyToPoly(srcQuad, 0, dstQuad, 0, 4)
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(src, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /**
     * Pure-Kotlin projective/bilinear point warp so selected vector strokes can be permanently
     * perspective-warped without rasterizing.
     */
    fun warpPointsPerspective(
        points: List<NormalizedPoint>,
        boundsLeft: Float,
        boundsTop: Float,
        boundsRight: Float,
        boundsBottom: Float,
        tiltX: Float,
        tiltY: Float,
        skewXDeg: Float,
        skewYDeg: Float,
    ): List<NormalizedPoint> {
        val bw = (boundsRight - boundsLeft).coerceAtLeast(0.02f)
        val bh = (boundsBottom - boundsTop).coerceAtLeast(0.02f)
        val dst = computePerspectiveQuad(bw, bh, tiltX, tiltY, skewXDeg, skewYDeg)
        val x0 = boundsLeft + dst[0]; val y0 = boundsTop + dst[1]
        val x1 = boundsLeft + dst[2]; val y1 = boundsTop + dst[3]
        val x2 = boundsLeft + dst[4]; val y2 = boundsTop + dst[5]
        val x3 = boundsLeft + dst[6]; val y3 = boundsTop + dst[7]
        return points.map { pt ->
            val u = ((pt.x - boundsLeft) / bw).coerceIn(-0.5f, 1.5f)
            val v = ((pt.y - boundsTop) / bh).coerceIn(-0.5f, 1.5f)
            val topX = x0 + (x1 - x0) * u
            val topY = y0 + (y1 - y0) * u
            val botX = x3 + (x2 - x3) * u
            val botY = y3 + (y2 - y3) * u
            NormalizedPoint(
                x = (topX + (botX - topX) * v).coerceIn(0f, 1f),
                y = (topY + (botY - topY) * v).coerceIn(0f, 1f),
                pressure = pt.pressure,
            )
        }
    }

    fun applyPixelate(src: Bitmap, amount: Float): Bitmap {
        val factor = (1f + amount.coerceIn(0f, 1f) * 28f).roundToInt().coerceIn(2, 32)
        val smallW = (src.width / factor).coerceAtLeast(4)
        val smallH = (src.height / factor).coerceAtLeast(4)
        val small = Bitmap.createScaledBitmap(src, smallW, smallH, false)
        val big = Bitmap.createScaledBitmap(small, src.width, src.height, false)
        small.recycle()
        return big
    }

    fun applyChromaticShift(src: Bitmap, amount: Float): Bitmap {
        val w = src.width
        val h = src.height
        val shift = (amount.coerceIn(0f, 1f) * min(w, h) * 0.024f).roundToInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val dst = IntArray(w * h)
        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                val xr = (x - shift).coerceIn(0, w - 1)
                val xb = (x + shift).coerceIn(0, w - 1)
                val pr = pixels[rowOff + xr]
                val pg = pixels[rowOff + x]
                val pb = pixels[rowOff + xb]
                val a = max(max(pr ushr 24, pg ushr 24), pb ushr 24)
                if (a == 0) continue
                dst[rowOff + x] = (a shl 24) or (pr and 0x00FF0000) or (pg and 0x0000FF00) or (pb and 0x000000FF)
            }
        }
        out.setPixels(dst, 0, w, 0, 0, w, h)
        return out
    }

    fun applyVignette(src: Bitmap, strength: Float): Bitmap {
        val w = src.width.toFloat()
        val h = src.height.toFloat()
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val rad = max(w, h) * 0.68f
        val alphaEdge = (strength.coerceIn(0f, 1f) * 210f).roundToInt().coerceIn(0, 235)
        val shader = RadialGradient(
            w * 0.5f, h * 0.5f, rad,
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(alphaEdge, 10, 10, 18)),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.shader = shader
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        canvas.drawRect(0f, 0f, w, h, paint)
        return out
    }

    /**
     * Pure-Kotlin deterministic dispersion particle generator sampling actual colors & origins
     * from [elements] so shattered shards match the drawing.
     */
    fun generateDispersionParticles(
        elements: List<StrokeElement>,
        fx: LayerEffectConfig,
        seed: Int = 42,
    ): List<DispersionParticle> {
        val amt = fx.dispersionAmount.coerceIn(0f, 1f)
        if (amt <= 0.01f || elements.isEmpty()) return emptyList()
        val visible = elements.filter { !it.isHidden && !it.isEraser && it.points.isNotEmpty() }
        if (visible.isEmpty()) return emptyList()

        val rng = Random(seed)
        val count = (18 + (amt * 110f)).roundToInt()
        val spread = 0.04f + fx.dispersionSpread.coerceIn(0f, 1f) * 0.28f
        val angRad = Math.toRadians(fx.dispersionAngleDeg.toDouble())
        val dirX = cos(angRad).toFloat()
        val dirY = sin(angRad).toFloat()
        val sizeScale = fx.dispersionSize.coerceIn(0.4f, 2.2f)

        val out = ArrayList<DispersionParticle>(count)
        repeat(count) {
            val el = visible[rng.nextInt(visible.size)]
            val anchor = el.points[rng.nextInt(el.points.size)]
            val travel = (0.12f + rng.nextFloat() * 0.88f) * spread
            val jitterAngle = (rng.nextFloat() - 0.5f) * 0.95f
            val jx = cos(angRad + jitterAngle).toFloat()
            val jy = sin(angRad + jitterAngle).toFloat()
            val nx = anchor.x + (dirX * 0.6f + jx * 0.4f) * travel
            val ny = anchor.y + (dirY * 0.6f + jy * 0.4f) * travel
            val falloff = (1f - (travel / (spread * 1.15f))).coerceIn(0.18f, 1f)
            val baseSize = (0.005f + rng.nextFloat() * 0.016f) * sizeScale * (0.55f + falloff * 0.55f)
            out.add(
                DispersionParticle(
                    xNorm = nx.coerceIn(0f, 1f),
                    yNorm = ny.coerceIn(0f, 1f),
                    sizeNorm = baseSize,
                    rotationDeg = rng.nextFloat() * 360f,
                    alpha = (falloff * el.opacity * (0.55f + rng.nextFloat() * 0.45f)).coerceIn(0.1f, 1f),
                    colorArgb = el.fillColorArgb ?: el.colorArgb,
                    style = fx.dispersionStyle,
                )
            )
        }
        return out
    }

    fun drawDispersionParticles(
        canvas: Canvas,
        particles: List<DispersionParticle>,
        width: Float,
        height: Float,
        alphaMultiplier: Float = 1f,
    ) {
        if (particles.isEmpty()) return
        val minDim = min(width, height)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val triPath = Path()
        for (pt in particles) {
            val px = pt.xNorm * width
            val py = pt.yNorm * height
            val r = (pt.sizeNorm * minDim).coerceAtLeast(1.5f)
            paint.color = pt.colorArgb.toInt()
            paint.alpha = (pt.alpha * alphaMultiplier * 255f).roundToInt().coerceIn(0, 255)
            canvas.save()
            canvas.translate(px, py)
            canvas.rotate(pt.rotationDeg)
            when (pt.style) {
                DispersionStyle.DUST -> canvas.drawCircle(0f, 0f, r * 0.8f, paint)
                DispersionStyle.PIXELS -> canvas.drawRect(-r * 0.7f, -r * 0.7f, r * 0.7f, r * 0.7f, paint)
                DispersionStyle.SPARKS -> {
                    canvas.drawRoundRect(RectF(-r * 1.4f, -r * 0.25f, r * 1.4f, r * 0.25f), r * 0.25f, r * 0.25f, paint)
                }
                DispersionStyle.SHARDS -> {
                    triPath.reset()
                    triPath.moveTo(0f, -r)
                    triPath.lineTo(r * 0.9f, r * 0.7f)
                    triPath.lineTo(-r * 0.8f, r * 0.5f)
                    triPath.close()
                    canvas.drawPath(triPath, paint)
                }
            }
            canvas.restore()
        }
    }

    /**
     * Converts dispersion particles into editable vector [StrokeElement]s so users can bake
     * dispersion directly onto selected drawings on the canvas.
     */
    fun bakeDispersionElements(
        elements: List<StrokeElement>,
        fx: LayerEffectConfig,
        groupId: String = "grp_${UUID.randomUUID().toString().take(8)}",
        seed: Int = 42,
    ): List<StrokeElement> {
        return generateDispersionParticles(elements, fx, seed).map { pt ->
            val r = pt.sizeNorm
            val kind = when (pt.style) {
                DispersionStyle.DUST -> ShapeKind.OVAL
                DispersionStyle.PIXELS -> ShapeKind.RECT
                DispersionStyle.SPARKS -> ShapeKind.STAR
                DispersionStyle.SHARDS -> ShapeKind.TRIANGLE
            }
            StrokeElement(
                id = UUID.randomUUID().toString(),
                groupId = groupId,
                points = listOf(
                    NormalizedPoint((pt.xNorm - r).coerceIn(0f, 1f), (pt.yNorm - r).coerceIn(0f, 1f)),
                    NormalizedPoint((pt.xNorm + r).coerceIn(0f, 1f), (pt.yNorm + r).coerceIn(0f, 1f)),
                ),
                colorArgb = pt.colorArgb,
                fillColorArgb = pt.colorArgb,
                shapeKind = kind,
                shapeFilled = true,
                opacity = pt.alpha,
                strokeWidthNorm = 0.004f,
            )
        }
    }

    /**
     * Draws a glossy mirror reflection of [sourceBmp] with alpha fade, optional blur softness,
     * gap offset, and optional horizontal water ripple slicing.
     */
    fun drawReflectionOfBitmap(
        canvas: Canvas,
        sourceBmp: Bitmap,
        boundsNorm: RectF?,
        fx: LayerEffectConfig,
        width: Float,
        height: Float,
        alphaMultiplier: Float = 1f,
    ) {
        val mode = fx.reflectionMode
        if (mode == ReflectionMode.OFF || fx.reflectionOpacity <= 0.01f) return
        val op = (fx.reflectionOpacity * alphaMultiplier).coerceIn(0f, 1f)
        if (op <= 0.005f) return

        val b = boundsNorm ?: RectF(0f, 0f, 1f, 1f)
        val bl = b.left * width
        val bt = b.top * height
        val br = b.right * width
        val bb = b.bottom * height
        val cx = (bl + br) * 0.5f
        val cy = (bt + bb) * 0.5f
        val gapX = fx.reflectionGap * width
        val gapY = fx.reflectionGap * height
        val fade = fx.reflectionFade.coerceIn(0.2f, 1f)

        val save = canvas.saveLayer(0f, 0f, width, height, null)
        try {
            val basePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (op * 255f).roundToInt()
                if (fx.reflectionBlur > 0.5f) {
                    maskFilter = BlurMaskFilter(fx.reflectionBlur.coerceIn(0.5f, 18f), BlurMaskFilter.Blur.NORMAL)
                }
            }
            val dstBmp = if (fx.reflectionBlur > 0.5f) {
                val factor = (1f + fx.reflectionBlur * 0.35f).coerceIn(1.5f, 8f)
                val sw = (sourceBmp.width / factor).roundToInt().coerceAtLeast(16)
                val sh = (sourceBmp.height / factor).roundToInt().coerceAtLeast(16)
                val down = Bitmap.createScaledBitmap(sourceBmp, sw, sh, true)
                Bitmap.createScaledBitmap(down, sourceBmp.width, sourceBmp.height, true).also { down.recycle() }
            } else {
                sourceBmp
            }

            canvas.save()
            when (mode) {
                ReflectionMode.BOTTOM -> {
                    canvas.translate(0f, bb * 2f + gapY)
                    canvas.scale(1f, -1f)
                }
                ReflectionMode.TOP -> {
                    canvas.translate(0f, bt * 2f - gapY)
                    canvas.scale(1f, -1f)
                }
                ReflectionMode.LEFT -> {
                    canvas.translate(bl * 2f - gapX, 0f)
                    canvas.scale(-1f, 1f)
                }
                ReflectionMode.RIGHT -> {
                    canvas.translate(br * 2f + gapX, 0f)
                    canvas.scale(-1f, 1f)
                }
                ReflectionMode.OFF -> {}
            }

            if (fx.reflectionRipple > 0.02f && (mode == ReflectionMode.BOTTOM || mode == ReflectionMode.TOP)) {
                val slices = 18
                val sliceH = (height / slices)
                val srcSliceH = dstBmp.height / slices.toFloat()
                val maxShift = fx.reflectionRipple * width * 0.022f
                val srcRect = Rect()
                val dstRect = RectF()
                for (i in 0 until slices) {
                    val t = i.toFloat() / slices
                    val wave = sin(t * 2.0 * PI * 3.5).toFloat() * maxShift * (1f - t * 0.3f)
                    srcRect.set(0, (i * srcSliceH).toInt(), dstBmp.width, ((i + 1) * srcSliceH).toInt().coerceAtMost(dstBmp.height))
                    dstRect.set(wave, i * sliceH, width + wave, (i + 1) * sliceH + 1f)
                    canvas.drawBitmap(dstBmp, srcRect, dstRect, basePaint)
                }
            } else {
                canvas.drawBitmap(dstBmp, null, RectF(0f, 0f, width, height), basePaint)
            }
            canvas.restore()
            if (dstBmp !== sourceBmp) dstBmp.recycle()

            // Gradient alpha fade mask
            val maskShader = when (mode) {
                ReflectionMode.BOTTOM -> LinearGradient(
                    0f, bb + gapY,
                    0f, bb + gapY + (bb - bt).coerceAtLeast(height * 0.25f) * fade,
                    Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP,
                )
                ReflectionMode.TOP -> LinearGradient(
                    0f, bt - gapY,
                    0f, bt - gapY - (bb - bt).coerceAtLeast(height * 0.25f) * fade,
                    Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP,
                )
                ReflectionMode.LEFT -> LinearGradient(
                    bl - gapX, cy,
                    bl - gapX - (br - bl).coerceAtLeast(width * 0.25f) * fade, cy,
                    Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP,
                )
                ReflectionMode.RIGHT -> LinearGradient(
                    br + gapX, cy,
                    br + gapX + (br - bl).coerceAtLeast(width * 0.25f) * fade, cy,
                    Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP,
                )
                ReflectionMode.OFF -> null
            }
            if (maskShader != null) {
                val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = maskShader
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                }
                canvas.drawRect(0f, 0f, width, height, maskPaint)
            }
        } finally {
            canvas.restoreToCount(save)
        }
    }

    /**
     * Pure-Kotlin helper that creates a grouped, mirrored, translucent copy of [elements]
     * for baking a Reflection onto a canvas selection.
     */
    fun bakeReflectionElements(
        elements: List<StrokeElement>,
        boundsLeft: Float,
        boundsTop: Float,
        boundsRight: Float,
        boundsBottom: Float,
        fx: LayerEffectConfig,
    ): List<StrokeElement> {
        val mode = if (fx.reflectionMode == ReflectionMode.OFF) ReflectionMode.BOTTOM else fx.reflectionMode
        val gap = fx.reflectionGap
        val op = fx.reflectionOpacity.coerceIn(0.1f, 0.9f)
        val groupId = "grp_${UUID.randomUUID().toString().take(8)}"
        return elements.filter { !it.isHidden && !it.isEraser }.map { el ->
            val mirrored = el.points.map { pt ->
                when (mode) {
                    ReflectionMode.BOTTOM -> NormalizedPoint(pt.x, (boundsBottom * 2f + gap - pt.y).coerceIn(0f, 1f), pt.pressure)
                    ReflectionMode.TOP -> NormalizedPoint(pt.x, (boundsTop * 2f - gap - pt.y).coerceIn(0f, 1f), pt.pressure)
                    ReflectionMode.LEFT -> NormalizedPoint((boundsLeft * 2f - gap - pt.x).coerceIn(0f, 1f), pt.y, pt.pressure)
                    ReflectionMode.RIGHT -> NormalizedPoint((boundsRight * 2f + gap - pt.x).coerceIn(0f, 1f), pt.y, pt.pressure)
                    ReflectionMode.OFF -> pt
                }
            }
            el.copy(
                id = UUID.randomUUID().toString(),
                groupId = groupId,
                points = mirrored,
                opacity = (el.opacity * op).coerceIn(0.05f, 1f),
            )
        }
    }

    private fun identityMatrix(): FloatArray = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )

    private fun saturationMatrix(sat: Float): FloatArray {
        val inv = 1f - sat
        val r = 0.213f * inv
        val g = 0.715f * inv
        val b = 0.072f * inv
        return floatArrayOf(
            r + sat, g, b, 0f, 0f,
            r, g + sat, b, 0f, 0f,
            r, g, b + sat, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    private fun hueMatrix(deg: Float): FloatArray {
        val rad = Math.toRadians(deg.toDouble())
        val cosV = cos(rad).toFloat()
        val sinV = sin(rad).toFloat()
        val lumR = 0.213f
        val lumG = 0.715f
        val lumB = 0.072f
        return floatArrayOf(
            lumR + cosV * (1f - lumR) + sinV * (-lumR), lumG + cosV * (-lumG) + sinV * (-lumG), lumB + cosV * (-lumB) + sinV * (1f - lumB), 0f, 0f,
            lumR + cosV * (-lumR) + sinV * 0.143f, lumG + cosV * (1f - lumG) + sinV * 0.140f, lumB + cosV * (-lumB) + sinV * (-0.283f), 0f, 0f,
            lumR + cosV * (-lumR) + sinV * (-(1f - lumR)), lumG + cosV * (-lumG) + sinV * lumG, lumB + cosV * (1f - lumB) + sinV * lumB, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    private fun multiplyMatrices(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(20)
        for (row in 0..3) {
            val r = row * 5
            for (col in 0..4) {
                var sum = a[r] * b[col] +
                    a[r + 1] * b[col + 5] +
                    a[r + 2] * b[col + 10] +
                    a[r + 3] * b[col + 15]
                if (col == 4) sum += a[r + 4]
                out[r + col] = sum
            }
        }
        return out
    }
}
