package com.example.engine

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.os.Build
import android.graphics.BlendMode
import com.example.data.model.BrushCategory
import com.example.data.model.BrushStyle
import com.example.data.model.NormalizedPoint
import com.example.data.model.StrokeElement
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Central procedural brush rendering engine supporting all categorized brush styles.
 * Used by both [CanvasRenderer] and the Brushes sheet live preview cards so every
 * preview matches the actual canvas stroke & exported animation identically.
 */
object BrushEngine {

    val defaultFavoriteBrushes: List<BrushStyle> = listOf(
        BrushStyle.PEN,
        BrushStyle.INK,
        BrushStyle.DIP_PEN_HARD,
        BrushStyle.MARKER,
        BrushStyle.PENCIL,
        BrushStyle.AIRBRUSH,
        BrushStyle.WATERCOLOR_ROUND,
        BrushStyle.GLOW,
    )

    val defaultRecentBrushes: List<BrushStyle> = listOf(
        BrushStyle.PEN,
        BrushStyle.INK,
        BrushStyle.MARKER,
        BrushStyle.PENCIL,
        BrushStyle.AIRBRUSH,
        BrushStyle.SMUDGE,
    )

    fun prefersDarkPreview(style: BrushStyle): Boolean = when (style) {
        BrushStyle.GLOW,
        BrushStyle.NEON_TUBE,
        BrushStyle.SOFT_GLOW,
        BrushStyle.SPARKLE_GLOW,
        BrushStyle.LIGHT_RAY,
        BrushStyle.STAR_FLARE,
        BrushStyle.SNOWFLAKE_STAMP,
        BrushStyle.FLAME_LICK,
        BrushStyle.GLITTER,
        BrushStyle.CLOUD_PUFF,
        BrushStyle.CHALK,
        BrushStyle.BUBBLES,
        -> true
        else -> false
    }

    fun defaultPreviewColorArgb(style: BrushStyle): Long = when (style) {
        BrushStyle.GLOW, BrushStyle.NEON_TUBE -> 0xFFFF1F71L
        BrushStyle.SOFT_GLOW, BrushStyle.STAR_FLARE -> 0xFF00D4FFL
        BrushStyle.SPARKLE_GLOW, BrushStyle.LIGHT_RAY -> 0xFFFFD166L
        BrushStyle.FLAME_LICK -> 0xFFFF5722L
        BrushStyle.GLITTER -> 0xFFFFD166L
        BrushStyle.CLOUD_PUFF -> 0xFFFFFFFFL
        BrushStyle.CHALK -> 0xFFF5F5F7L
        BrushStyle.SNOWFLAKE_STAMP -> 0xFF90E0EFL
        BrushStyle.BUBBLES -> 0xFF00D4FFL
        BrushStyle.GRASS_BLADE, BrushStyle.LEAF_SCATTER -> 0xFF06D6A0L
        BrushStyle.RAIN_STREAK -> 0xFF00A6FFL
        BrushStyle.HEART_STAMP, BrushStyle.FLOWER_STAMP -> 0xFFFF4D8DL
        BrushStyle.STAR_STAMP -> 0xFFFFB703L
        BrushStyle.DIAMOND_STAMP -> 0xFF00B4D8L
        BrushStyle.HIGHLIGHTER -> 0xFFFFE600L
        BrushStyle.WATERCOLOR_ROUND, BrushStyle.WATERCOLOR_MIX,
        BrushStyle.WATERCOLOR_EDGE, BrushStyle.WATERCOLOR_BLEED,
        BrushStyle.WATERCOLOR_WASH -> 0xFF2196F3L
        BrushStyle.MARKER, BrushStyle.ALCOHOL_MARKER, BrushStyle.FLAT_MARKER -> 0xFFFF1F71L
        BrushStyle.CRAYON, BrushStyle.OIL_PASTEL, BrushStyle.WAX_CRAYON -> 0xFFFF7043L
        BrushStyle.PENCIL, BrushStyle.MECHANICAL_PENCIL,
        BrushStyle.GRAPHITE_SOFT, BrushStyle.CHARCOAL -> 0xFF2C2C38L
        BrushStyle.COLOR_PENCIL -> 0xFF7B2CBFL
        BrushStyle.ACRYLIC_BRUSH, BrushStyle.OIL_ROUGH,
        BrushStyle.IMPASTO, BrushStyle.PALETTE_KNIFE -> 0xFFE63946L
        else -> 0xFF181822L
    }

    fun isDarkBrushCanvas(colorArgb: Long, style: BrushStyle): Boolean {
        if (prefersDarkPreview(style)) return true
        val l = Color.luminance(colorArgb.toInt())
        return l > 0.72f
    }

    fun buildPreviewStrokePoints(): List<NormalizedPoint> = listOf(
        NormalizedPoint(0.10f, 0.62f, 0.35f),
        NormalizedPoint(0.20f, 0.38f, 0.78f),
        NormalizedPoint(0.32f, 0.28f, 1.05f),
        NormalizedPoint(0.46f, 0.56f, 1.15f),
        NormalizedPoint(0.60f, 0.72f, 0.95f),
        NormalizedPoint(0.75f, 0.34f, 0.85f),
        NormalizedPoint(0.90f, 0.42f, 0.32f),
    )

    private fun styleAlpha(style: BrushStyle): Float = when (style) {
        BrushStyle.MARKER, BrushStyle.ALCOHOL_MARKER -> 0.55f
        BrushStyle.HIGHLIGHTER -> 0.38f
        BrushStyle.FLAT_MARKER -> 0.72f
        BrushStyle.PENCIL -> 0.74f
        BrushStyle.MECHANICAL_PENCIL -> 0.82f
        BrushStyle.GRAPHITE_SOFT, BrushStyle.CHARCOAL -> 0.68f
        BrushStyle.COLOR_PENCIL, BrushStyle.PASTEL_SOFT -> 0.76f
        BrushStyle.CHALK -> 0.78f
        BrushStyle.AIRBRUSH -> 0.42f
        BrushStyle.AIRBRUSH_SOFT -> 0.28f
        BrushStyle.AIRBRUSH_PARTICLE, BrushStyle.AIRBRUSH_GRAIN -> 0.65f
        BrushStyle.SOFT_SHADE -> 0.24f
        BrushStyle.BLUR_BRUSH -> 0.30f
        BrushStyle.SMUDGE -> 0.30f
        BrushStyle.WATERCOLOR_ROUND -> 0.52f
        BrushStyle.WATERCOLOR_MIX -> 0.45f
        BrushStyle.WATERCOLOR_EDGE -> 0.48f
        BrushStyle.WATERCOLOR_BLEED -> 0.36f
        BrushStyle.WATERCOLOR_WASH -> 0.28f
        BrushStyle.SUMI_INK -> 0.86f
        BrushStyle.GLASS_PEN -> 0.70f
        BrushStyle.CRAYON, BrushStyle.WAX_CRAYON -> 0.85f
        BrushStyle.OIL_PASTEL -> 0.88f
        BrushStyle.DRY_BRUSH -> 0.76f
        BrushStyle.SOFT_GLOW, BrushStyle.LIGHT_RAY -> 0.68f
        BrushStyle.SMOKE_WISP -> 0.38f
        BrushStyle.CLOUD_PUFF -> 0.70f
        BrushStyle.SPONGE -> 0.55f
        else -> 1f
    }

    private fun styleWidthMultiplier(style: BrushStyle): Float = when (style) {
        BrushStyle.MAPPING_PEN, BrushStyle.MECHANICAL_PENCIL, BrushStyle.BALLPOINT_PEN -> 0.62f
        BrushStyle.TECHNICAL_PEN, BrushStyle.GLASS_PEN -> 0.82f
        BrushStyle.PENCIL, BrushStyle.COLOR_PENCIL -> 0.85f
        BrushStyle.MARKER, BrushStyle.ALCOHOL_MARKER -> 1.9f
        BrushStyle.FLAT_MARKER, BrushStyle.HIGHLIGHTER -> 2.35f
        BrushStyle.AIRBRUSH -> 2.2f
        BrushStyle.AIRBRUSH_SOFT, BrushStyle.SOFT_SHADE -> 2.8f
        BrushStyle.SMUDGE, BrushStyle.BLUR_BRUSH -> 2.9f
        BrushStyle.WATERCOLOR_ROUND, BrushStyle.WATERCOLOR_MIX, BrushStyle.WATERCOLOR_EDGE -> 2.0f
        BrushStyle.WATERCOLOR_BLEED -> 2.3f
        BrushStyle.WATERCOLOR_WASH -> 3.0f
        BrushStyle.SUMI_INK, BrushStyle.ROUND_PAINT, BrushStyle.GOUACHE -> 1.5f
        BrushStyle.FLAT_PAINT, BrushStyle.ACRYLIC_BRUSH, BrushStyle.OIL_ROUGH,
        BrushStyle.PALETTE_KNIFE, BrushStyle.IMPASTO -> 2.1f
        BrushStyle.CRAYON, BrushStyle.OIL_PASTEL, BrushStyle.WAX_CRAYON,
        BrushStyle.CHARCOAL, BrushStyle.CHALK, BrushStyle.PASTEL_SOFT -> 1.35f
        BrushStyle.FELT_TIP_HARD, BrushStyle.FELT_TIP_SOFT -> 1.25f
        BrushStyle.LIGHT_RAY -> 2.6f
        BrushStyle.SOFT_GLOW -> 2.0f
        else -> 1f
    }

    fun configureStrokePaint(
        paint: Paint,
        el: StrokeElement,
        strokePx: Float,
        isOnionTint: Boolean,
    ) {
        val style = el.brushStyle
        val flowMul = el.brushTuning?.clamped()?.flow ?: 1f
        val colorAlpha = ((el.colorArgb ushr 24) and 0xFFL).toInt()
        paint.color = el.colorArgb.toInt()
        paint.alpha = if (colorAlpha == 0) {
            0
        } else {
            ((colorAlpha / 255f) * el.opacity.coerceIn(0f, 1f) * styleAlpha(style) * flowMul * 255f)
                .toInt().coerceIn(8, 255)
        }
        paint.strokeWidth = (strokePx * styleWidthMultiplier(style)).coerceAtLeast(1.1f)
        paint.strokeCap = when (style) {
            BrushStyle.MARKER, BrushStyle.FLAT_MARKER, BrushStyle.HIGHLIGHTER,
            BrushStyle.FLAT_PAINT, BrushStyle.PALETTE_KNIFE, BrushStyle.CHISEL_NIB -> Paint.Cap.SQUARE
            BrushStyle.DIGITAL_PEN, BrushStyle.FELT_TIP_HARD -> Paint.Cap.BUTT
            else -> Paint.Cap.ROUND
        }
        paint.strokeJoin = if (style == BrushStyle.FLAT_PAINT || style == BrushStyle.PALETTE_KNIFE) {
            Paint.Join.BEVEL
        } else {
            Paint.Join.ROUND
        }
        if (isOnionTint) return

        when (style) {
            BrushStyle.DIP_PEN_SOFT, BrushStyle.FELT_TIP_SOFT, BrushStyle.GRAPHITE_SOFT ->
                paint.maskFilter = BlurMaskFilter((strokePx * 0.22f).coerceAtLeast(0.8f), BlurMaskFilter.Blur.NORMAL)
            BrushStyle.AIRBRUSH ->
                paint.maskFilter = BlurMaskFilter((strokePx * 1.0f).coerceAtLeast(2f), BlurMaskFilter.Blur.NORMAL)
            BrushStyle.AIRBRUSH_SOFT, BrushStyle.SOFT_SHADE ->
                paint.maskFilter = BlurMaskFilter((strokePx * 1.55f).coerceAtLeast(3.5f), BlurMaskFilter.Blur.NORMAL)
            BrushStyle.SMUDGE, BrushStyle.BLUR_BRUSH ->
                paint.maskFilter = BlurMaskFilter((strokePx * 1.55f).coerceAtLeast(4f), BlurMaskFilter.Blur.NORMAL)
            BrushStyle.WATERCOLOR_BLEED, BrushStyle.WATERCOLOR_WASH ->
                paint.maskFilter = BlurMaskFilter((strokePx * 0.9f).coerceAtLeast(2f), BlurMaskFilter.Blur.NORMAL)
            BrushStyle.WATERCOLOR_ROUND, BrushStyle.WATERCOLOR_MIX ->
                paint.maskFilter = BlurMaskFilter((strokePx * 0.38f).coerceAtLeast(1.2f), BlurMaskFilter.Blur.NORMAL)
            BrushStyle.GLOW ->
                paint.maskFilter = BlurMaskFilter((strokePx * 0.85f).coerceAtLeast(2f), BlurMaskFilter.Blur.NORMAL)
            BrushStyle.NEON_TUBE ->
                paint.maskFilter = BlurMaskFilter((strokePx * 1.15f).coerceAtLeast(3f), BlurMaskFilter.Blur.NORMAL)
            BrushStyle.SOFT_GLOW, BrushStyle.SPARKLE_GLOW ->
                paint.maskFilter = BlurMaskFilter((strokePx * 1.35f).coerceAtLeast(3f), BlurMaskFilter.Blur.NORMAL)
            BrushStyle.LIGHT_RAY ->
                paint.maskFilter = BlurMaskFilter((strokePx * 1.65f).coerceAtLeast(4f), BlurMaskFilter.Blur.NORMAL)
            BrushStyle.CRAYON, BrushStyle.WAX_CRAYON ->
                paint.pathEffect = DashPathEffect(floatArrayOf(strokePx * 0.7f, strokePx * 0.45f, strokePx * 0.25f, strokePx * 0.35f), 0f)
            BrushStyle.CHALK ->
                paint.pathEffect = DashPathEffect(floatArrayOf(strokePx * 0.55f, strokePx * 0.3f, strokePx * 0.2f, strokePx * 0.4f), 0f)
            BrushStyle.CHARCOAL ->
                paint.pathEffect = DashPathEffect(floatArrayOf(strokePx * 0.9f, strokePx * 0.32f, strokePx * 0.4f, strokePx * 0.28f), 0f)
            BrushStyle.PASTEL_SOFT ->
                paint.pathEffect = DashPathEffect(floatArrayOf(strokePx * 1.1f, strokePx * 0.3f), 0f)
            BrushStyle.DASHED_LINE ->
                paint.pathEffect = DashPathEffect(floatArrayOf(strokePx * 2.1f, strokePx * 1.3f), 0f)
            BrushStyle.DOTTED_LINE ->
                paint.pathEffect = DashPathEffect(floatArrayOf(0.5f, strokePx * 1.65f), 0f)
            else -> {}
        }
    }

    /**
     * Draws a freehand stroke element (or returns false if caller should fall back).
     */
    fun drawBrushStroke(
        canvas: Canvas,
        el: StrokeElement,
        basePaint: Paint,
        width: Float,
        height: Float,
        strokePx: Float,
        isOnionTint: Boolean,
    ) {
        if (el.points.isEmpty()) return
        val style = el.brushStyle
        val seed = el.id.hashCode() xor ((el.points.first().x * 997f).toInt() shl 4)

        if (el.points.size == 1) {
            val pt = el.points.first()
            val dotPaint = Paint(basePaint).apply { this.style = Paint.Style.FILL }
            canvas.drawCircle(pt.x * width, pt.y * height, (basePaint.strokeWidth * pt.pressure * 0.5f).coerceAtLeast(1.2f), dotPaint)
            return
        }

        // Let custom-tuned brushes always honor taper, jitter, spacing, and pressure response
        val hasCustomDynamics = el.brushTuning != null && !el.brushTuning.isDefault
        if (hasCustomDynamics && !isOnionTint) {
            drawTaperedOrNibStroke(canvas, el, basePaint, width, height, strokePx)
            return
        }

        // 1. Pixel, halftone, screentone, and dither brushes
        when (style) {
            BrushStyle.PIXEL_1PX -> {
                BrushStampRenderer.drawPixelStroke(canvas, el, basePaint, width, height, strokePx, isDot = false, chunky = false)
                return
            }
            BrushStyle.PIXEL_DOT -> {
                BrushStampRenderer.drawPixelStroke(canvas, el, basePaint, width, height, strokePx, isDot = true, chunky = false)
                return
            }
            BrushStyle.PIXEL_BLOCK -> {
                BrushStampRenderer.drawPixelStroke(canvas, el, basePaint, width, height, strokePx, isDot = false, chunky = true)
                return
            }
            BrushStyle.HALFTONE_DOT -> {
                BrushStampRenderer.drawHalftoneOrDither(canvas, el, basePaint, width, height, strokePx, mode = 0)
                return
            }
            BrushStyle.SCREENTONE_LINE -> {
                BrushStampRenderer.drawHalftoneOrDither(canvas, el, basePaint, width, height, strokePx, mode = 1)
                return
            }
            BrushStyle.DITHER_BRUSH -> {
                BrushStampRenderer.drawHalftoneOrDither(canvas, el, basePaint, width, height, strokePx, mode = 2)
                return
            }
            else -> {}
        }

        // 2. Spray & grain particle brushes
        when (style) {
            BrushStyle.AIRBRUSH_PARTICLE -> {
                BrushStampRenderer.drawSprayDots(canvas, el, basePaint, width, height, strokePx, seed, 10, 1.9f, 0.08f, 0.24f, 0.85f)
                return
            }
            BrushStyle.AIRBRUSH_GRAIN -> {
                BrushStampRenderer.drawSprayDots(canvas, el, basePaint, width, height, strokePx, seed, 14, 2.2f, 0.05f, 0.16f, 0.65f)
                return
            }
            BrushStyle.NOISE_BRUSH -> {
                BrushStampRenderer.drawSprayDots(canvas, el, basePaint, width, height, strokePx, seed, 16, 1.55f, 0.07f, 0.22f, 0.9f)
                return
            }
            BrushStyle.SPLATTER -> {
                BrushStampRenderer.drawSprayDots(canvas, el, basePaint, width, height, strokePx, seed, 8, 2.3f, 0.14f, 0.62f, 0.95f, splatterStreaks = true)
                return
            }
            BrushStyle.SPECKLE -> {
                BrushStampRenderer.drawSprayDots(canvas, el, basePaint, width, height, strokePx, seed, 6, 1.85f, 0.06f, 0.2f, 0.8f)
                return
            }
            BrushStyle.SAND_BRUSH -> {
                BrushStampRenderer.drawSprayDots(canvas, el, basePaint, width, height, strokePx, seed, 18, 1.75f, 0.05f, 0.13f, 0.72f)
                return
            }
            BrushStyle.SPONGE -> {
                BrushStampRenderer.drawSprayDots(canvas, el, basePaint, width, height, strokePx, seed, 5, 1.45f, 0.28f, 0.62f, 0.55f)
                return
            }
            else -> {}
        }

        // 3. Stamp, nature, and decorative trail brushes
        when (style) {
            BrushStyle.CHAIN_LINK, BrushStyle.STITCH_SEAM, BrushStyle.HEART_STAMP,
            BrushStyle.STAR_STAMP, BrushStyle.DIAMOND_STAMP, BrushStyle.FLOWER_STAMP,
            BrushStyle.SNOWFLAKE_STAMP, BrushStyle.MUSIC_STAMP, BrushStyle.STAR_FLARE,
            BrushStyle.BUBBLES, BrushStyle.CLOUD_PUFF, BrushStyle.SMOKE_WISP,
            BrushStyle.GRASS_BLADE, BrushStyle.LEAF_SCATTER, BrushStyle.RAIN_STREAK,
            BrushStyle.FLAME_LICK, BrushStyle.GLITTER, BrushStyle.CONFETTI,
            BrushStyle.CROSSHATCH -> {
                BrushStampRenderer.drawStampTrail(canvas, el, basePaint, width, height, strokePx, seed)
                return
            }
            else -> {}
        }

        // 4. Progressive fade smudge / blur trail
        if ((style == BrushStyle.SMUDGE || style == BrushStyle.BLUR_BRUSH) && !isOnionTint) {
            val n = el.points.size
            val baseAlpha = el.opacity.coerceIn(0f, 1f) * if (style == BrushStyle.SMUDGE) 85f else 68f
            val smudgePaint = Paint(basePaint)
            for (i in 0 until n - 1) {
                val p0 = el.points[i]
                val p1 = el.points[i + 1]
                val t = 1f - (i.toFloat() / n.toFloat()) * 0.72f
                smudgePaint.alpha = (baseAlpha * t).toInt().coerceIn(8, 220)
                smudgePaint.strokeWidth = (strokePx * (2.8f - (i.toFloat() / n) * 1.1f)).coerceAtLeast(3.5f)
                canvas.drawLine(p0.x * width, p0.y * height, p1.x * width, p1.y * height, smudgePaint)
            }
            return
        }

        // 5. Tapered / pressure / calligraphy ribbon strokes
        if (isTaperedOrCalligraphy(style) || el.tapered) {
            drawTaperedOrNibStroke(canvas, el, basePaint, width, height, strokePx)
            return
        }

        // 6. Standard smooth path (with optional multi-pass textures/halos)
        val path = BrushStampRenderer.buildSmoothPath(el.points, width, height, closed = el.isClosedPath)

        when (style) {
            BrushStyle.DOUBLE_LINE -> {
                val off = (strokePx * 0.65f).coerceAtLeast(2f)
                val rail = Paint(basePaint).apply { strokeWidth = (strokePx * 0.36f).coerceAtLeast(1.2f) }
                canvas.save(); canvas.translate(0f, -off); canvas.drawPath(path, rail); canvas.restore()
                canvas.save(); canvas.translate(0f, off); canvas.drawPath(path, rail); canvas.restore()
                return
            }
            BrushStyle.WATERCOLOR_EDGE -> {
                val rim = Paint(basePaint).apply {
                    strokeWidth = basePaint.strokeWidth * 1.12f
                    alpha = (basePaint.alpha * 0.55f).toInt().coerceIn(10, 200)
                }
                canvas.drawPath(path, rim)
                val inner = Paint(basePaint).apply {
                    color = lightenColor(el.colorArgb.toInt(), 0.28f)
                    strokeWidth = basePaint.strokeWidth * 0.82f
                    alpha = (basePaint.alpha * 0.72f).toInt()
                    maskFilter = BlurMaskFilter((strokePx * 0.45f).coerceAtLeast(1.2f), BlurMaskFilter.Blur.NORMAL)
                }
                canvas.drawPath(path, inner)
                return
            }
            BrushStyle.WATERCOLOR_MIX -> {
                canvas.drawPath(path, basePaint)
                val bloom = Paint(basePaint).apply {
                    color = lightenColor(el.colorArgb.toInt(), 0.18f)
                    strokeWidth = basePaint.strokeWidth * 0.65f
                    alpha = (basePaint.alpha * 0.6f).toInt()
                }
                canvas.save()
                canvas.translate(strokePx * 0.22f, strokePx * 0.18f)
                canvas.drawPath(path, bloom)
                canvas.restore()
                return
            }
            BrushStyle.OIL_ROUGH, BrushStyle.OIL_HAIR, BrushStyle.DRY_BRUSH,
            BrushStyle.SCRATCH_BRUSH, BrushStyle.ROUGH_SKETCH -> {
                val strands = when (style) {
                    BrushStyle.OIL_HAIR -> 6
                    BrushStyle.OIL_ROUGH -> 5
                    BrushStyle.DRY_BRUSH -> 5
                    BrushStyle.SCRATCH_BRUSH -> 4
                    else -> 3
                }
                val rng = Random(seed)
                val strandPaint = Paint(basePaint)
                val spread = strokePx * if (style == BrushStyle.ROUGH_SKETCH) 0.55f else 0.82f
                repeat(strands) { sIdx ->
                    val offX = (rng.nextFloat() - 0.5f) * spread
                    val offY = (rng.nextFloat() - 0.5f) * spread
                    strandPaint.strokeWidth = (strokePx * when (style) {
                        BrushStyle.OIL_HAIR -> 0.24f
                        BrushStyle.ROUGH_SKETCH -> 0.34f
                        BrushStyle.SCRATCH_BRUSH -> 0.22f
                        else -> 0.48f
                    } * (0.7f + rng.nextFloat() * 0.6f)).coerceAtLeast(0.9f)
                    strandPaint.alpha = (basePaint.alpha * (0.45f + 0.45f * (sIdx.toFloat() / strands))).toInt().coerceIn(16, 255)
                    if (style == BrushStyle.DRY_BRUSH || style == BrushStyle.SCRATCH_BRUSH) {
                        strandPaint.pathEffect = DashPathEffect(
                            floatArrayOf(strokePx * (1.2f + rng.nextFloat()), strokePx * (0.35f + rng.nextFloat() * 0.5f)),
                            rng.nextFloat() * strokePx,
                        )
                    }
                    canvas.save()
                    canvas.translate(offX, offY)
                    canvas.drawPath(path, strandPaint)
                    canvas.restore()
                }
                return
            }
            BrushStyle.IMPASTO -> {
                val shadow = Paint(basePaint).apply {
                    color = darkenColor(el.colorArgb.toInt(), 0.38f)
                    strokeWidth = basePaint.strokeWidth * 1.05f
                }
                canvas.save(); canvas.translate(strokePx * 0.22f, strokePx * 0.28f); canvas.drawPath(path, shadow); canvas.restore()
                canvas.drawPath(path, basePaint)
                val highlight = Paint(basePaint).apply {
                    color = lightenColor(el.colorArgb.toInt(), 0.45f)
                    strokeWidth = basePaint.strokeWidth * 0.32f
                    alpha = (basePaint.alpha * 0.72f).toInt()
                }
                canvas.save(); canvas.translate(-strokePx * 0.2f, -strokePx * 0.22f); canvas.drawPath(path, highlight); canvas.restore()
                return
            }
            BrushStyle.PALETTE_KNIFE -> {
                canvas.drawPath(path, basePaint)
                val scrape = Paint(basePaint).apply {
                    color = lightenColor(el.colorArgb.toInt(), 0.36f)
                    strokeWidth = (strokePx * 0.24f).coerceAtLeast(1.1f)
                    alpha = (basePaint.alpha * 0.6f).toInt()
                }
                canvas.save(); canvas.translate(-strokePx * 0.42f, -strokePx * 0.12f); canvas.drawPath(path, scrape); canvas.restore()
                return
            }
            else -> {}
        }

        // Default primary stroke
        canvas.drawPath(path, basePaint)

        // Secondary overlays for Glow, Crayon, Wax, Chalk, Sparkle
        if (!isOnionTint) {
            when (style) {
                BrushStyle.GLOW, BrushStyle.NEON_TUBE -> {
                    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.WHITE
                        alpha = (el.opacity.coerceIn(0f, 1f) * 235f).toInt()
                        this.style = Paint.Style.STROKE
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        strokeWidth = (strokePx * if (style == BrushStyle.NEON_TUBE) 0.34f else 0.42f).coerceAtLeast(1.2f)
                        if (el.alphaClipped) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) blendMode = BlendMode.SRC_ATOP
                            else xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
                        }
                    }
                    canvas.drawPath(path, corePaint)
                }
                BrushStyle.SPARKLE_GLOW -> {
                    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.WHITE
                        alpha = (el.opacity.coerceIn(0f, 1f) * 210f).toInt()
                        this.style = Paint.Style.STROKE
                        strokeCap = Paint.Cap.ROUND
                        strokeWidth = (strokePx * 0.28f).coerceAtLeast(1.1f)
                    }
                    canvas.drawPath(path, corePaint)
                    val sparkleEl = el.copy(brushStyle = BrushStyle.GLITTER, strokeWidthNorm = el.strokeWidthNorm * 0.9f)
                    BrushStampRenderer.drawStampTrail(canvas, sparkleEl, basePaint, width, height, strokePx * 0.9f, seed)
                }
                BrushStyle.CRAYON, BrushStyle.WAX_CRAYON, BrushStyle.CHALK, BrushStyle.OIL_PASTEL -> {
                    val toothPaint = Paint(basePaint).apply {
                        strokeWidth = (strokePx * 0.65f).coerceAtLeast(1.2f)
                        alpha = (basePaint.alpha * 0.55f).toInt()
                        pathEffect = DashPathEffect(floatArrayOf(strokePx * 0.3f, strokePx * 0.55f), strokePx * 0.4f)
                    }
                    canvas.save()
                    canvas.translate(strokePx * 0.25f, strokePx * 0.2f)
                    canvas.drawPath(path, toothPaint)
                    canvas.restore()
                }
                BrushStyle.BALLPOINT_PEN -> {
                    val grit = Paint(basePaint).apply {
                        strokeWidth = (strokePx * 0.32f).coerceAtLeast(0.8f)
                        alpha = (basePaint.alpha * 0.35f).toInt()
                        pathEffect = DashPathEffect(floatArrayOf(strokePx * 0.6f, strokePx * 0.4f), 0f)
                    }
                    canvas.drawPath(path, grit)
                }
                else -> {}
            }
        }
    }

    private fun isTaperedOrCalligraphy(style: BrushStyle): Boolean = when (style) {
        BrushStyle.INK,
        BrushStyle.DIP_PEN_HARD,
        BrushStyle.DIP_PEN_SOFT,
        BrushStyle.G_PEN,
        BrushStyle.MAPPING_PEN,
        BrushStyle.GENIUS_PEN,
        BrushStyle.FADE_PEN,
        BrushStyle.FOUNTAIN_PEN,
        BrushStyle.BRUSH_PEN,
        BrushStyle.GLASS_PEN,
        BrushStyle.CALLIGRAPHY,
        BrushStyle.CHISEL_NIB,
        BrushStyle.ITALIC_PEN,
        BrushStyle.SCRIPT_BRUSH,
        BrushStyle.SUMI_INK,
        -> true
        else -> false
    }

    private fun drawTaperedOrNibStroke(
        canvas: Canvas,
        el: StrokeElement,
        basePaint: Paint,
        width: Float,
        height: Float,
        strokePx: Float,
    ) {
        val style = el.brushStyle
        val isAngledNib = style == BrushStyle.CALLIGRAPHY || style == BrushStyle.CHISEL_NIB ||
            style == BrushStyle.ITALIC_PEN || style == BrushStyle.FOUNTAIN_PEN
        val segPaint = Paint(basePaint).apply {
            this.style = Paint.Style.STROKE
            strokeCap = if (style == BrushStyle.CHISEL_NIB) Paint.Cap.SQUARE else Paint.Cap.ROUND
        }
        val sampledPoints = BrushStampRenderer.sampleCubicPolyline(
            points = el.points,
            closed = el.isClosedPath,
            subdivisionsPerSegment = 8,
        )
        val n = sampledPoints.size
        val baseA = basePaint.alpha
        val wMult = styleWidthMultiplier(style)
        val tuning = el.brushTuning?.clamped()
        val taperStrength = tuning?.taper ?: 0.35f
        val pressureExp = tuning?.pressureResponse ?: 1.0f
        val jitterAmp = (tuning?.jitter ?: 0f) * strokePx * 0.65f
        val spacingStep = if (tuning != null && tuning.spacing > 1.05f) {
            (tuning.spacing).toInt().coerceIn(1, 3)
        } else 1
        val pressureAffectsOpacity = style == BrushStyle.PENCIL ||
            style == BrushStyle.MECHANICAL_PENCIL ||
            style == BrushStyle.CHARCOAL ||
            style == BrushStyle.WATERCOLOR_ROUND ||
            style == BrushStyle.WATERCOLOR_WASH ||
            style == BrushStyle.WATERCOLOR_MIX ||
            style == BrushStyle.AIRBRUSH ||
            style == BrushStyle.AIRBRUSH_SOFT ||
            style == BrushStyle.SOFT_SHADE ||
            style == BrushStyle.FADE_PEN ||
            style == BrushStyle.SUMI_INK ||
            style == BrushStyle.DRY_BRUSH
        val rng = if (jitterAmp > 0.1f) Random(el.id.hashCode() xor 0x5A3C) else null
        var prevWidth = -1f
        var i = 0
        while (i < n - 1) {
            val nextIdx = (i + spacingStep).coerceAtMost(n - 1)
            val p0 = sampledPoints[i]
            val p1 = sampledPoints[nextIdx]
            val t = i.toFloat() / (n - 1).coerceAtLeast(1)
            val headTaper = if (el.isClosedPath || n <= 3) 1f else when (style) {
                BrushStyle.FADE_PEN -> ((i + 1) / (n * 0.28f).coerceAtLeast(2f)).coerceAtMost(1f)
                BrushStyle.BRUSH_PEN, BrushStyle.G_PEN, BrushStyle.SUMI_INK -> ((i + 1) / 4f).coerceAtMost(1f)
                else -> ((i + 1) / 3f).coerceAtMost(1f)
            }
            val tailTaper = if (el.isClosedPath || n <= 3) 1f else when (style) {
                BrushStyle.FADE_PEN -> ((n - 1 - i) / (n * 0.35f).coerceAtLeast(2f)).coerceAtMost(1f)
                BrushStyle.BRUSH_PEN, BrushStyle.G_PEN, BrushStyle.SUMI_INK -> ((n - 1 - i) / 5f).coerceAtMost(1f)
                else -> ((n - 1 - i) / 3f).coerceAtMost(1f)
            }
            val rawEndTaper = min(headTaper, tailTaper).coerceAtLeast(
                if (style == BrushStyle.DIP_PEN_HARD || style == BrushStyle.FADE_PEN) 0.14f else 0.28f
            )
            val endTaper = if (el.isClosedPath || n <= 3) 1f else {
                1f - (1f - rawEndTaper) * (taperStrength / 0.35f).coerceIn(0f, 1.8f)
            }
            val rawP = ((p0.pressure + p1.pressure) * 0.5f).coerceIn(0.12f, 1.6f)
            val avgPressure = Math.pow(rawP.toDouble(), pressureExp.toDouble()).toFloat().coerceIn(0.16f, 1.8f)
            var widthFactor = endTaper.coerceAtLeast(0.08f) * avgPressure * wMult

            if (isAngledNib) {
                val dx = (p1.x - p0.x) * width
                val dy = (p1.y - p0.y) * height
                val nibAngle = Math.toRadians(if (style == BrushStyle.ITALIC_PEN) 35.0 else 45.0)
                val segAngle = kotlin.math.atan2(dy.toDouble(), dx.toDouble())
                val contrast = 0.28f + 1.38f * abs(sin(segAngle - nibAngle)).toFloat()
                widthFactor *= contrast
            } else if (style == BrushStyle.SCRIPT_BRUSH) {
                widthFactor *= if (p1.y > p0.y) 1.35f else 0.52f
            } else if (style == BrushStyle.G_PEN) {
                widthFactor *= 1.15f
            }

            var alphaScale = 1f
            if (style == BrushStyle.FADE_PEN && !el.isClosedPath) {
                alphaScale *= min(t / 0.22f, (1f - t) / 0.25f).coerceIn(0.18f, 1f)
            }
            if (pressureAffectsOpacity) {
                alphaScale *= (0.38f + 0.62f * avgPressure.coerceIn(0f, 1.15f))
            }
            segPaint.alpha = (baseA * alphaScale).toInt().coerceIn(8, 255)
            val rawWidth = (strokePx * widthFactor).coerceAtLeast(1.0f)
            val smoothedWidth = if (prevWidth < 0f) rawWidth else (prevWidth * 0.35f + rawWidth * 0.65f)
            prevWidth = smoothedWidth
            segPaint.strokeWidth = smoothedWidth
            val jx = if (rng != null) (rng.nextFloat() - 0.5f) * 2f * jitterAmp else 0f
            val jy = if (rng != null) (rng.nextFloat() - 0.5f) * 2f * jitterAmp else 0f
            canvas.drawLine(p0.x * width + jx, p0.y * height + jy, p1.x * width + jx, p1.y * height + jy, segPaint)
            i = nextIdx
        }
    }

    private fun lightenColor(color: Int, factor: Float): Int {
        val r = (Color.red(color) + (255 - Color.red(color)) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * factor).toInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), r, g, b)
    }

    private fun darkenColor(color: Int, factor: Float): Int {
        val r = (Color.red(color) * (1f - factor)).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * (1f - factor)).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * (1f - factor)).toInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), r, g, b)
    }

    fun brushesInCategory(category: BrushCategory): List<BrushStyle> =
        BrushStyle.entries.filter { it.category == category }
}
