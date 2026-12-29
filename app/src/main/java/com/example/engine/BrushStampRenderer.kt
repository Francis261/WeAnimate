package com.example.engine

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import com.example.data.model.BrushCategory
import com.example.data.model.BrushStyle
import com.example.data.model.NormalizedPoint
import com.example.data.model.StrokeElement
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural stamp & decorative FX stroke renderer used by [BrushEngine]
 * for pattern, nature, light, pixel, and stamp brushes so every brush renders
 * identically on the live canvas, exports, and Brushes sheet previews.
 */
object BrushStampRenderer {

    data class SamplePoint(
        val x: Float,
        val y: Float,
        val angleRad: Float,
        val pressure: Float,
        val progress: Float,
    )

    fun sampleAlongPoints(
        points: List<NormalizedPoint>,
        width: Float,
        height: Float,
        spacingPx: Float,
        maxSamples: Int = 220,
        closed: Boolean = false,
    ): List<SamplePoint> {
        if (points.isEmpty()) return emptyList()
        if (points.size == 1) {
            return listOf(SamplePoint(points[0].x * width, points[0].y * height, 0f, points[0].pressure, 0f))
        }
        val path = buildSmoothPath(points, width, height, closed = closed)

        val pm = PathMeasure(path, closed)
        val totalLen = pm.length
        if (totalLen <= 0.5f) {
            return listOf(SamplePoint(points[0].x * width, points[0].y * height, 0f, points[0].pressure, 0f))
        }
        val step = max(spacingPx, totalLen / maxSamples.toFloat()).coerceAtLeast(1.5f)
        val pos = FloatArray(2)
        val tan = FloatArray(2)
        val out = ArrayList<SamplePoint>()
        var d = 0f
        val maxIdx = (points.size - 1).coerceAtLeast(0)
        while (d <= totalLen) {
            if (pm.getPosTan(d, pos, tan)) {
                val t = (d / totalLen).coerceIn(0f, 1f)
                val idxF = if (closed) t * points.size else t * maxIdx
                val i0 = idxF.toInt().coerceIn(0, maxIdx)
                val i1 = if (closed) (i0 + 1) % points.size else (i0 + 1).coerceAtMost(maxIdx)
                val frac = (idxF - idxF.toInt()).coerceIn(0f, 1f)
                val interpPressure = points[i0].pressure + (points[i1].pressure - points[i0].pressure) * frac
                out.add(
                    SamplePoint(
                        x = pos[0],
                        y = pos[1],
                        angleRad = atan2(tan[1].toDouble(), tan[0].toDouble()).toFloat(),
                        pressure = interpPressure.coerceIn(0.25f, 1.5f),
                        progress = t,
                    ),
                )
            }
            d += step
        }
        return out
    }

    fun drawPixelStroke(
        canvas: Canvas,
        el: StrokeElement,
        basePaint: Paint,
        width: Float,
        height: Float,
        strokePx: Float,
        isDot: Boolean,
        chunky: Boolean,
    ) {
        val cell = (strokePx * if (chunky) 1.55f else 0.9f).coerceAtLeast(3f)
        val samples = sampleAlongPoints(el.points, width, height, cell * 0.45f, maxSamples = 320, closed = el.isClosedPath)
        val p = Paint(basePaint).apply {
            isAntiAlias = isDot
            style = Paint.Style.FILL
        }
        val drawn = HashSet<Long>()
        for (s in samples) {
            val gx = (s.x / cell).roundToInt()
            val gy = (s.y / cell).roundToInt()
            val key = (gx.toLong() shl 32) xor (gy.toLong() and 0xFFFFFFFFL)
            if (!drawn.add(key)) continue
            val cx = gx * cell
            val cy = gy * cell
            if (isDot) {
                canvas.drawCircle(cx, cy, cell * 0.44f, p)
            } else {
                canvas.drawRect(cx - cell * 0.5f, cy - cell * 0.5f, cx + cell * 0.5f, cy + cell * 0.5f, p)
            }
        }
    }

    fun drawHalftoneOrDither(
        canvas: Canvas,
        el: StrokeElement,
        basePaint: Paint,
        width: Float,
        height: Float,
        strokePx: Float,
        mode: Int, // 0 = halftone dot, 1 = screentone line, 2 = dither checker
    ) {
        val spacing = (strokePx * 0.72f).coerceAtLeast(4.5f)
        val samples = sampleAlongPoints(el.points, width, height, spacing * 0.55f, maxSamples = 260, closed = el.isClosedPath)
        val radiusSpan = max(1, ((strokePx * 0.95f) / spacing).roundToInt())
        val p = Paint(basePaint).apply { style = Paint.Style.FILL }
        val visited = HashSet<Long>()
        for (s in samples) {
            val cgx = (s.x / spacing).roundToInt()
            val cgy = (s.y / spacing).roundToInt()
            for (dx in -radiusSpan..radiusSpan) {
                for (dy in -radiusSpan..radiusSpan) {
                    val gx = cgx + dx
                    val gy = cgy + dy
                    val dist = hypot(dx.toFloat(), dy.toFloat())
                    if (dist > radiusSpan + 0.15f) continue
                    val key = (gx.toLong() shl 32) xor (gy.toLong() and 0xFFFFFFFFL)
                    if (!visited.add(key)) continue
                    val cx = gx * spacing
                    val cy = gy * spacing
                    when (mode) {
                        0 -> {
                            val r = (spacing * 0.36f * (1f - dist / (radiusSpan + 0.75f))).coerceAtLeast(1.1f)
                            canvas.drawCircle(cx, cy, r, p)
                        }
                        1 -> {
                            if ((gy + gx) % 2 == 0) {
                                p.style = Paint.Style.STROKE
                                p.strokeWidth = (spacing * 0.24f).coerceAtLeast(1f)
                                val half = spacing * 0.52f
                                canvas.drawLine(cx - half, cy - half, cx + half, cy + half, p)
                            }
                        }
                        else -> {
                            if ((gx + gy) and 1 == 0) {
                                p.style = Paint.Style.FILL
                                val hs = spacing * 0.45f
                                canvas.drawRect(cx - hs, cy - hs, cx + hs, cy + hs, p)
                            }
                        }
                    }
                }
            }
        }
    }

    fun drawSprayDots(
        canvas: Canvas,
        el: StrokeElement,
        basePaint: Paint,
        width: Float,
        height: Float,
        strokePx: Float,
        seed: Int,
        dotsPerSample: Int,
        spreadMult: Float,
        minRMult: Float,
        maxRMult: Float,
        alphaScale: Float,
        splatterStreaks: Boolean = false,
    ) {
        val rng = Random(seed)
        val spacing = (strokePx * 0.55f).coerceAtLeast(3f)
        val samples = sampleAlongPoints(el.points, width, height, spacing, maxSamples = 180, closed = el.isClosedPath)
        val p = Paint(basePaint).apply { style = Paint.Style.FILL }
        val baseA = basePaint.alpha
        for (s in samples) {
            repeat(dotsPerSample) {
                val angle = rng.nextFloat() * (2f * PI.toFloat())
                val dist = rng.nextFloat() * rng.nextFloat() * strokePx * spreadMult
                val px = s.x + cos(angle) * dist
                val py = s.y + sin(angle) * dist
                val r = (strokePx * (minRMult + rng.nextFloat() * (maxRMult - minRMult))).coerceAtLeast(0.75f)
                p.alpha = (baseA * alphaScale * (0.45f + rng.nextFloat() * 0.55f)).toInt().coerceIn(10, 255)
                if (splatterStreaks && rng.nextFloat() > 0.72f) {
                    canvas.save()
                    canvas.translate(px, py)
                    canvas.rotate(rng.nextFloat() * 360f)
                    canvas.drawOval(RectF(-r * 1.9f, -r * 0.65f, r * 1.9f, r * 0.65f), p)
                    canvas.restore()
                } else {
                    canvas.drawCircle(px, py, r, p)
                }
            }
        }
    }

    fun drawStampTrail(
        canvas: Canvas,
        el: StrokeElement,
        basePaint: Paint,
        width: Float,
        height: Float,
        strokePx: Float,
        seed: Int,
    ) {
        val rng = Random(seed)
        val spacingMult = when (el.brushStyle) {
            BrushStyle.CHAIN_LINK -> 1.55f
            BrushStyle.HEART_STAMP, BrushStyle.STAR_STAMP, BrushStyle.DIAMOND_STAMP,
            BrushStyle.FLOWER_STAMP, BrushStyle.SNOWFLAKE_STAMP, BrushStyle.MUSIC_STAMP -> 1.65f
            BrushStyle.BUBBLES -> 1.55f
            BrushStyle.CLOUD_PUFF, BrushStyle.SMOKE_WISP -> 0.85f
            BrushStyle.GRASS_BLADE -> 0.52f
            BrushStyle.LEAF_SCATTER -> 1.25f
            BrushStyle.RAIN_STREAK -> 1.3f
            BrushStyle.FLAME_LICK -> 0.55f
            BrushStyle.GLITTER, BrushStyle.CONFETTI -> 0.9f
            BrushStyle.STAR_FLARE -> 1.85f
            BrushStyle.CROSSHATCH -> 0.78f
            else -> 1.2f
        }
        val samples = sampleAlongPoints(el.points, width, height, (strokePx * spacingMult).coerceAtLeast(4f), maxSamples = 140, closed = el.isClosedPath)
        val p = Paint(basePaint)
        val baseColor = basePaint.color
        val baseA = basePaint.alpha

        for ((i, s) in samples.withIndex()) {
            val deg = Math.toDegrees(s.angleRad.toDouble()).toFloat()
            val sz = strokePx * s.pressure
            when (el.brushStyle) {
                BrushStyle.CHAIN_LINK -> {
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = (sz * 0.28f).coerceAtLeast(1.5f)
                    canvas.save()
                    canvas.translate(s.x, s.y)
                    canvas.rotate(deg)
                    if (i % 2 == 0) {
                        canvas.drawOval(RectF(-sz * 0.9f, -sz * 0.42f, sz * 0.9f, sz * 0.42f), p)
                    } else {
                        canvas.drawLine(-sz * 0.55f, 0f, sz * 0.55f, 0f, p)
                        p.alpha = (baseA * 0.7f).toInt()
                        canvas.drawOval(RectF(-sz * 0.65f, -sz * 0.26f, sz * 0.65f, sz * 0.26f), p)
                        p.alpha = baseA
                    }
                    canvas.restore()
                }
                BrushStyle.STITCH_SEAM -> {
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = (sz * 0.22f).coerceAtLeast(1.4f)
                    canvas.save()
                    canvas.translate(s.x, s.y)
                    canvas.rotate(deg)
                    val len = sz * 0.55f
                    canvas.drawLine(-len, -len * 0.65f, len, len * 0.65f, p)
                    canvas.drawLine(-len, len * 0.65f, len, -len * 0.65f, p)
                    canvas.restore()
                }
                BrushStyle.HEART_STAMP -> {
                    p.style = Paint.Style.FILL
                    val r = sz * 0.72f
                    canvas.save()
                    canvas.translate(s.x, s.y)
                    canvas.rotate((rng.nextFloat() - 0.5f) * 26f)
                    val path = Path().apply {
                        moveTo(0f, r * 0.85f)
                        cubicTo(-r * 1.15f, r * 0.1f, -r * 0.95f, -r * 0.95f, 0f, -r * 0.3f)
                        cubicTo(r * 0.95f, -r * 0.95f, r * 1.15f, r * 0.1f, 0f, r * 0.85f)
                        close()
                    }
                    canvas.drawPath(path, p)
                    canvas.restore()
                }
                BrushStyle.STAR_STAMP -> {
                    p.style = Paint.Style.FILL
                    drawStar(canvas, s.x, s.y, sz * 0.82f, sz * 0.36f, 5, rng.nextFloat() * 36f, p)
                }
                BrushStyle.DIAMOND_STAMP -> {
                    p.style = Paint.Style.FILL
                    val rx = sz * 0.62f
                    val ry = sz * 0.92f
                    canvas.save()
                    canvas.translate(s.x, s.y)
                    canvas.rotate((rng.nextFloat() - 0.5f) * 20f)
                    val path = Path().apply {
                        moveTo(0f, -ry); lineTo(rx, 0f); lineTo(0f, ry); lineTo(-rx, 0f); close()
                    }
                    canvas.drawPath(path, p)
                    val hi = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.WHITE
                        alpha = (baseA * 0.55f).toInt()
                        style = Paint.Style.FILL
                    }
                    val inner = Path().apply {
                        moveTo(0f, -ry * 0.55f); lineTo(rx * 0.45f, 0f); lineTo(0f, ry * 0.55f); lineTo(-rx * 0.45f, 0f); close()
                    }
                    canvas.drawPath(inner, hi)
                    canvas.restore()
                }
                BrushStyle.FLOWER_STAMP -> {
                    p.style = Paint.Style.FILL
                    canvas.save()
                    canvas.translate(s.x, s.y)
                    canvas.rotate(rng.nextFloat() * 72f)
                    val pr = sz * 0.38f
                    for (k in 0 until 5) {
                        val a = k * (2f * PI.toFloat() / 5f)
                        canvas.drawCircle(cos(a) * pr * 1.15f, sin(a) * pr * 1.15f, pr, p)
                    }
                    val centerP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.rgb(255, 224, 102)
                        alpha = baseA
                    }
                    canvas.drawCircle(0f, 0f, pr * 0.68f, centerP)
                    canvas.restore()
                }
                BrushStyle.SNOWFLAKE_STAMP -> {
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = (sz * 0.16f).coerceAtLeast(1.2f)
                    p.strokeCap = Paint.Cap.ROUND
                    val r = sz * 0.85f
                    canvas.save()
                    canvas.translate(s.x, s.y)
                    canvas.rotate(rng.nextFloat() * 30f)
                    for (k in 0 until 6) {
                        canvas.save()
                        canvas.rotate(k * 60f)
                        canvas.drawLine(0f, 0f, 0f, -r, p)
                        canvas.drawLine(0f, -r * 0.62f, -r * 0.28f, -r * 0.82f, p)
                        canvas.drawLine(0f, -r * 0.62f, r * 0.28f, -r * 0.82f, p)
                        canvas.restore()
                    }
                    canvas.restore()
                }
                BrushStyle.MUSIC_STAMP -> {
                    p.style = Paint.Style.FILL
                    canvas.save()
                    canvas.translate(s.x, s.y)
                    canvas.rotate((rng.nextFloat() - 0.5f) * 18f)
                    val r = sz * 0.34f
                    canvas.drawOval(RectF(-r * 1.25f, r * 0.45f, r * 0.2f, r * 1.4f), p)
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = (sz * 0.14f).coerceAtLeast(1.2f)
                    canvas.drawLine(r * 0.15f, r * 0.85f, r * 0.15f, -r * 1.25f, p)
                    canvas.drawLine(r * 0.15f, -r * 1.25f, r * 1.05f, -r * 0.75f, p)
                    p.style = Paint.Style.FILL
                    canvas.restore()
                }
                BrushStyle.STAR_FLARE -> {
                    val glow = Paint(p).apply {
                        maskFilter = BlurMaskFilter((sz * 0.45f).coerceAtLeast(2f), BlurMaskFilter.Blur.NORMAL)
                        alpha = (baseA * 0.85f).toInt()
                    }
                    drawStar(canvas, s.x, s.y, sz * 1.25f, sz * 0.18f, 4, rng.nextFloat() * 45f, glow)
                    val core = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; alpha = baseA }
                    drawStar(canvas, s.x, s.y, sz * 0.85f, sz * 0.14f, 4, rng.nextFloat() * 45f, core)
                }
                BrushStyle.BUBBLES -> {
                    val r = sz * (0.45f + rng.nextFloat() * 0.65f)
                    val ox = (rng.nextFloat() - 0.5f) * sz * 0.8f
                    val oy = (rng.nextFloat() - 0.5f) * sz * 0.8f
                    p.style = Paint.Style.FILL
                    p.alpha = (baseA * 0.20f).toInt()
                    canvas.drawCircle(s.x + ox, s.y + oy, r, p)
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = (r * 0.16f).coerceAtLeast(1.1f)
                    p.alpha = (baseA * 0.85f).toInt()
                    canvas.drawCircle(s.x + ox, s.y + oy, r, p)
                    val hi = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; alpha = (baseA * 0.8f).toInt() }
                    canvas.drawCircle(s.x + ox - r * 0.34f, s.y + oy - r * 0.34f, (r * 0.22f).coerceAtLeast(1f), hi)
                }
                BrushStyle.CLOUD_PUFF, BrushStyle.SMOKE_WISP -> {
                    val isSmoke = el.brushStyle == BrushStyle.SMOKE_WISP
                    p.style = Paint.Style.FILL
                    p.alpha = (baseA * if (isSmoke) 0.18f else 0.42f).toInt()
                    p.maskFilter = BlurMaskFilter((sz * if (isSmoke) 0.85f else 0.4f).coerceAtLeast(2f), BlurMaskFilter.Blur.NORMAL)
                    repeat(if (isSmoke) 2 else 3) {
                        val ox = (rng.nextFloat() - 0.5f) * sz * 1.15f
                        val oy = (rng.nextFloat() - 0.5f) * sz * 0.7f
                        val r = sz * (0.55f + rng.nextFloat() * 0.5f)
                        canvas.drawCircle(s.x + ox, s.y + oy, r, p)
                    }
                    p.maskFilter = null
                }
                BrushStyle.GRASS_BLADE -> {
                    p.style = Paint.Style.STROKE
                    p.strokeCap = Paint.Cap.ROUND
                    val blades = 2 + rng.nextInt(2)
                    repeat(blades) {
                        val bx = s.x + (rng.nextFloat() - 0.5f) * sz * 0.9f
                        val lean = (rng.nextFloat() - 0.5f) * sz * 1.2f
                        val h = sz * (1.2f + rng.nextFloat() * 1.1f)
                        p.strokeWidth = (sz * 0.18f).coerceAtLeast(1.3f)
                        val bp = Path().apply {
                            moveTo(bx, s.y + sz * 0.35f)
                            quadTo(bx + lean * 0.35f, s.y - h * 0.4f, bx + lean, s.y - h)
                        }
                        canvas.drawPath(bp, p)
                    }
                }
                BrushStyle.LEAF_SCATTER -> {
                    p.style = Paint.Style.FILL
                    canvas.save()
                    canvas.translate(s.x + (rng.nextFloat() - 0.5f) * sz, s.y + (rng.nextFloat() - 0.5f) * sz)
                    canvas.rotate(deg + (rng.nextFloat() - 0.5f) * 140f)
                    val l = sz * (0.7f + rng.nextFloat() * 0.45f)
                    val w = l * 0.48f
                    val lp = Path().apply {
                        moveTo(-l, 0f)
                        quadTo(0f, -w * 1.5f, l, 0f)
                        quadTo(0f, w * 1.5f, -l, 0f)
                        close()
                    }
                    p.alpha = (baseA * (0.72f + rng.nextFloat() * 0.28f)).toInt()
                    canvas.drawPath(lp, p)
                    canvas.restore()
                }
                BrushStyle.RAIN_STREAK -> {
                    p.style = Paint.Style.STROKE
                    p.strokeCap = Paint.Cap.ROUND
                    p.strokeWidth = (sz * 0.14f).coerceAtLeast(1.1f)
                    val ox = (rng.nextFloat() - 0.5f) * sz * 1.6f
                    val oy = (rng.nextFloat() - 0.5f) * sz * 1.2f
                    val len = sz * (1.2f + rng.nextFloat() * 0.9f)
                    p.alpha = (baseA * (0.45f + rng.nextFloat() * 0.45f)).toInt()
                    canvas.drawLine(s.x + ox, s.y + oy - len * 0.5f, s.x + ox - len * 0.28f, s.y + oy + len * 0.5f, p)
                }
                BrushStyle.FLAME_LICK -> {
                    p.style = Paint.Style.FILL
                    val ox = (rng.nextFloat() - 0.5f) * sz * 0.5f
                    val r = sz * (0.55f + rng.nextFloat() * 0.4f)
                    p.color = baseColor
                    p.alpha = (baseA * 0.58f).toInt()
                    p.maskFilter = BlurMaskFilter((r * 0.5f).coerceAtLeast(2f), BlurMaskFilter.Blur.NORMAL)
                    canvas.drawCircle(s.x + ox, s.y, r, p)
                    p.color = Color.rgb(255, 226, 98)
                    p.alpha = (baseA * 0.65f).toInt()
                    canvas.drawCircle(s.x + ox * 0.5f, s.y - r * 0.18f, r * 0.5f, p)
                    p.maskFilter = null
                }
                BrushStyle.GLITTER, BrushStyle.CONFETTI -> {
                    val isConfetti = el.brushStyle == BrushStyle.CONFETTI
                    p.style = Paint.Style.FILL
                    val palette = if (isConfetti) {
                        intArrayOf(baseColor, Color.rgb(255, 209, 102), Color.rgb(6, 214, 160), Color.rgb(0, 166, 255), Color.rgb(255, 79, 139))
                    } else {
                        intArrayOf(baseColor, Color.WHITE, Color.rgb(255, 236, 153))
                    }
                    repeat(3) {
                        val px = s.x + (rng.nextFloat() - 0.5f) * sz * 1.9f
                        val py = s.y + (rng.nextFloat() - 0.5f) * sz * 1.9f
                        p.color = palette[rng.nextInt(palette.size)]
                        p.alpha = (baseA * (0.65f + rng.nextFloat() * 0.35f)).toInt()
                        if (isConfetti) {
                            canvas.save()
                            canvas.translate(px, py)
                            canvas.rotate(rng.nextFloat() * 180f)
                            canvas.drawRect(-sz * 0.34f, -sz * 0.16f, sz * 0.34f, sz * 0.16f, p)
                            canvas.restore()
                        } else {
                            drawStar(canvas, px, py, sz * (0.28f + rng.nextFloat() * 0.36f), sz * 0.11f, 4, rng.nextFloat() * 45f, p)
                        }
                    }
                    p.color = baseColor
                }
                BrushStyle.CROSSHATCH -> {
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = (sz * 0.13f).coerceAtLeast(1f)
                    val len = sz * 0.85f
                    p.alpha = (baseA * 0.72f).toInt()
                    canvas.drawLine(s.x - len, s.y - len, s.x + len, s.y + len, p)
                    canvas.drawLine(s.x - len, s.y + len, s.x + len, s.y - len, p)
                }
                else -> {}
            }
        }
    }

    private fun drawStar(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        outerR: Float,
        innerR: Float,
        points: Int,
        rotationDeg: Float,
        paint: Paint,
    ) {
        val path = Path()
        val total = points * 2
        val baseRad = Math.toRadians(rotationDeg.toDouble() - 90.0)
        for (i in 0 until total) {
            val a = baseRad + i * (Math.PI / points)
            val r = if (i % 2 == 0) outerR else innerR
            val px = cx + (r * cos(a)).toFloat()
            val py = cy + (r * sin(a)).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        canvas.drawPath(path, paint)
    }

    fun hasCubicHandles(points: List<NormalizedPoint>): Boolean =
        points.any { it.hasCubicHandles }

    fun buildSmoothPath(
        points: List<NormalizedPoint>,
        width: Float,
        height: Float,
        closed: Boolean = false,
    ): Path {
        val path = Path()
        if (points.isEmpty()) return path
        val first = points.first()
        path.moveTo(first.x * width, first.y * height)
        if (points.size == 1) {
            if (closed) path.close()
            return path
        }

        if (hasCubicHandles(points)) {
            val segCount = if (closed) points.size else points.size - 1
            for (i in 0 until segCount) {
                val p0 = points[i]
                val p1 = points[(i + 1) % points.size]
                val c1x = (if (p0.hasOutHandle) p0.outHandleX!! else p0.x) * width
                val c1y = (if (p0.hasOutHandle) p0.outHandleY!! else p0.y) * height
                val c2x = (if (p1.hasInHandle) p1.inHandleX!! else p1.x) * width
                val c2y = (if (p1.hasInHandle) p1.inHandleY!! else p1.y) * height
                if (p0.hasOutHandle || p1.hasInHandle) {
                    path.cubicTo(c1x, c1y, c2x, c2y, p1.x * width, p1.y * height)
                } else {
                    path.lineTo(p1.x * width, p1.y * height)
                }
            }
            if (closed) path.close()
            return path
        }

        if (points.size == 2) {
            val last = points.last()
            path.lineTo(last.x * width, last.y * height)
            if (closed) path.close()
            return path
        }

        if (closed && points.size in 3..7) {
            for (i in 1 until points.size) {
                path.lineTo(points[i].x * width, points[i].y * height)
            }
            path.close()
            return path
        }

        if (closed && points.size >= 8) {
            val last = points.last()
            path.reset()
            path.moveTo((last.x + first.x) * 0.5f * width, (last.y + first.y) * 0.5f * height)
            for (i in points.indices) {
                val curr = points[i]
                val next = points[(i + 1) % points.size]
                path.quadTo(
                    curr.x * width,
                    curr.y * height,
                    (curr.x + next.x) * 0.5f * width,
                    (curr.y + next.y) * 0.5f * height,
                )
            }
            path.close()
            return path
        }

        for (i in 1 until points.size - 1) {
            val curr = points[i]
            val next = points[i + 1]
            path.quadTo(
                curr.x * width,
                curr.y * height,
                (curr.x + next.x) * 0.5f * width,
                (curr.y + next.y) * 0.5f * height,
            )
        }
        val last = points.last()
        path.lineTo(last.x * width, last.y * height)
        return path
    }

    /**
     * Builds a smooth filled path honoring cubic Bézier control handles and EVEN_ODD winding.
     */
    fun buildFilledPath(
        points: List<NormalizedPoint>,
        width: Float,
        height: Float,
    ): Path = buildSmoothPath(points, width, height, closed = true).apply {
        fillType = Path.FillType.EVEN_ODD
    }

    /**
     * Evaluates cubic Bézier segments into dense polyline samples while smoothly
     * interpolating per-point pressure so variable-width brushes follow curves faithfully.
     */
    fun sampleCubicPolyline(
        points: List<NormalizedPoint>,
        closed: Boolean = false,
        subdivisionsPerSegment: Int = 8,
    ): List<NormalizedPoint> {
        if (points.size < 2) return points
        if (!hasCubicHandles(points)) {
            return if (closed && points.size >= 3) points + points.first() else points
        }
        val steps = subdivisionsPerSegment.coerceIn(2, 20)
        val out = ArrayList<NormalizedPoint>(points.size * steps)
        val segCount = if (closed) points.size else points.size - 1
        out.add(points.first())
        for (i in 0 until segCount) {
            val p0 = points[i]
            val p1 = points[(i + 1) % points.size]
            if (!p0.hasOutHandle && !p1.hasInHandle) {
                out.add(p1)
                continue
            }
            val c1x = if (p0.hasOutHandle) p0.outHandleX!! else p0.x
            val c1y = if (p0.hasOutHandle) p0.outHandleY!! else p0.y
            val c2x = if (p1.hasInHandle) p1.inHandleX!! else p1.x
            val c2y = if (p1.hasInHandle) p1.inHandleY!! else p1.y
            for (s in 1..steps) {
                val t = s.toFloat() / steps.toFloat()
                val mt = 1f - t
                val x = mt * mt * mt * p0.x + 3f * mt * mt * t * c1x + 3f * mt * t * t * c2x + t * t * t * p1.x
                val y = mt * mt * mt * p0.y + 3f * mt * mt * t * c1y + 3f * mt * t * t * c2y + t * t * t * p1.y
                val pr = p0.pressure + (p1.pressure - p0.pressure) * t
                out.add(NormalizedPoint(x, y, pr))
            }
        }
        return out
    }
}
