package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.media.ExifInterface
import android.net.Uri
import com.example.data.model.NormalizedPoint
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class MediaCropAspect(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    SIXTEEN_NINE("16:9", 16f / 9f),
    NINE_SIXTEEN("9:16", 9f / 16f),
}

enum class BgRemovalMode(val label: String) {
    AUTO_CORNERS("Smart Auto"),
    FLOOD_FROM_TAP("Tap Region"),
    COLOR_KEY("Color Key"),
}

enum class MediaImportDestination {
    CANVAS_LAYER,
    CANVAS_STICKER,
    MY_ASSETS,
    BOTH_CANVAS_AND_ASSET,
    REFERENCE_WINDOW,
}

data class NormRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    fun clamped(minSize: Float = 0.08f): NormRect {
        val l = left.coerceIn(0f, 1f - minSize)
        val t = top.coerceIn(0f, 1f - minSize)
        val r = right.coerceIn(l + minSize, 1f)
        val b = bottom.coerceIn(t + minSize, 1f)
        return NormRect(l, t, r, b)
    }

    val width: Float get() = (right - left).coerceAtLeast(0.01f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.01f)
}

/**
 * Pure Android Bitmap editing engine used by the pre-import photo editor:
 * Crop, Transform (rotate / flip / scale / offset), Freehand Lasso cutout, and
 * edge-aware Background Removal.
 */
object MediaEditEngine {

    const val MAX_EDIT_DIMENSION = 1440

    fun decodeBitmapForEditing(
        context: Context,
        uri: Uri,
        maxDimension: Int = MAX_EDIT_DIMENSION,
    ): Bitmap? = runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return@runCatching null

        var sampleSize = 1
        while (max(rawW / sampleSize, rawH / sampleSize) > maxDimension) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@runCatching null

        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val oriented = applyExifOrientation(decoded, orientation)
        val argb = if (oriented.config == Bitmap.Config.ARGB_8888) {
            oriented
        } else {
            oriented.copy(Bitmap.Config.ARGB_8888, false)
        }
        ensureMaxDimension(argb, maxDimension)
    }.getOrNull()

    private fun applyExifOrientation(bmp: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bmp
        }
        return runCatching {
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        }.getOrDefault(bmp)
    }

    fun ensureMaxDimension(src: Bitmap, maxDim: Int = MAX_EDIT_DIMENSION): Bitmap {
        val largest = max(src.width, src.height)
        if (largest <= maxDim) return src
        val ratio = maxDim.toFloat() / largest.toFloat()
        val nw = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val nh = (src.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }

    fun computeAspectCropRect(srcW: Int, srcH: Int, targetRatio: Float?): NormRect {
        if (targetRatio == null || srcW <= 0 || srcH <= 0) return NormRect(0.05f, 0.05f, 0.95f, 0.95f)
        val srcRatio = srcW.toFloat() / srcH.toFloat()
        return if (srcRatio > targetRatio) {
            val cropW = (targetRatio / srcRatio).coerceIn(0.15f, 1f)
            val pad = (1f - cropW) * 0.5f
            NormRect(pad, 0f, 1f - pad, 1f).clamped()
        } else {
            val cropH = (srcRatio / targetRatio).coerceIn(0.15f, 1f)
            val pad = (1f - cropH) * 0.5f
            NormRect(0f, pad, 1f, 1f - pad).clamped()
        }
    }

    fun cropNormalized(src: Bitmap, rect: NormRect): Bitmap {
        val r = rect.clamped(minSize = 0.05f)
        val x = (r.left * src.width).roundToInt().coerceIn(0, (src.width - 1).coerceAtLeast(0))
        val y = (r.top * src.height).roundToInt().coerceIn(0, (src.height - 1).coerceAtLeast(0))
        val w = (r.width * src.width).roundToInt().coerceIn(1, src.width - x)
        val h = (r.height * src.height).roundToInt().coerceIn(1, src.height - y)
        return Bitmap.createBitmap(src, x, y, w, h)
            .let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) }
    }

    fun transformBitmap(
        src: Bitmap,
        rotationDeg: Float,
        flipH: Boolean,
        flipV: Boolean,
        scale: Float = 1f,
        offsetXNorm: Float = 0f,
        offsetYNorm: Float = 0f,
        expandBoundsForRotation: Boolean = true,
    ): Bitmap {
        val normScale = scale.coerceIn(0.35f, 3.5f)
        val hasTranslate = abs(offsetXNorm) > 0.002f || abs(offsetYNorm) > 0.002f
        val hasCustomZoom = abs(normScale - 1f) > 0.002f
        val isRightAngle = (abs(rotationDeg) % 90f) < 0.5f

        val outW: Int
        val outH: Int
        if (expandBoundsForRotation && !hasTranslate && !hasCustomZoom) {
            if (isRightAngle && (abs(rotationDeg).roundToInt() % 180) != 0) {
                outW = src.height
                outH = src.width
            } else {
                val rad = Math.toRadians(rotationDeg.toDouble())
                val c = abs(kotlin.math.cos(rad)).toFloat()
                val s = abs(kotlin.math.sin(rad)).toFloat()
                outW = (src.width * c + src.height * s).roundToInt().coerceIn(1, MAX_EDIT_DIMENSION)
                outH = (src.width * s + src.height * c).roundToInt().coerceIn(1, MAX_EDIT_DIMENSION)
            }
        } else {
            outW = src.width
            outH = src.height
        }

        val out = Bitmap.createBitmap(outW.coerceAtLeast(1), outH.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val matrix = Matrix().apply {
            postTranslate(-src.width * 0.5f, -src.height * 0.5f)
            postScale(
                if (flipH) -normScale else normScale,
                if (flipV) -normScale else normScale,
            )
            postRotate(rotationDeg)
            postTranslate(
                outW * 0.5f + offsetXNorm * outW,
                outH * 0.5f + offsetYNorm * outH,
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, matrix, paint)
        return out
    }

    fun applyLassoCutout(
        src: Bitmap,
        polygonNorm: List<NormalizedPoint>,
        keepInside: Boolean,
        featherPx: Float = 2f,
    ): Bitmap {
        if (polygonNorm.size < 3) return src
        val w = src.width
        val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val path = buildLassoPath(polygonNorm, w.toFloat(), h.toFloat())

        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            if (featherPx > 0.5f) {
                maskFilter = BlurMaskFilter(featherPx.coerceIn(0.5f, 24f), BlurMaskFilter.Blur.NORMAL)
            }
        }

        if (keepInside) {
            canvas.drawPath(path, maskPaint)
            val srcPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            }
            canvas.drawBitmap(src, 0f, 0f, srcPaint)
        } else {
            canvas.drawBitmap(src, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
            canvas.drawPath(path, maskPaint)
        }
        return out
    }

    private fun buildLassoPath(pts: List<NormalizedPoint>, w: Float, h: Float): Path {
        val path = Path()
        if (pts.isEmpty()) return path
        val p0 = pts[0]
        path.moveTo(p0.x.coerceIn(0f, 1f) * w, p0.y.coerceIn(0f, 1f) * h)
        if (pts.size >= 3) {
            for (i in 1 until pts.size) {
                val prev = pts[i - 1]
                val curr = pts[i]
                val midX = ((prev.x + curr.x) * 0.5f).coerceIn(0f, 1f) * w
                val midY = ((prev.y + curr.y) * 0.5f).coerceIn(0f, 1f) * h
                path.quadTo(prev.x.coerceIn(0f, 1f) * w, prev.y.coerceIn(0f, 1f) * h, midX, midY)
            }
            val last = pts.last()
            path.lineTo(last.x.coerceIn(0f, 1f) * w, last.y.coerceIn(0f, 1f) * h)
        } else {
            for (i in 1 until pts.size) {
                path.lineTo(pts[i].x.coerceIn(0f, 1f) * w, pts[i].y.coerceIn(0f, 1f) * h)
            }
        }
        path.close()
        return path
    }

    fun sampleColorAtNormalized(src: Bitmap, xNorm: Float, yNorm: Float): Int {
        val x = (xNorm.coerceIn(0f, 1f) * (src.width - 1)).roundToInt()
        val y = (yNorm.coerceIn(0f, 1f) * (src.height - 1)).roundToInt()
        return src.getPixel(x, y)
    }

    /**
     * Real pixel-level background removal supporting:
     * - [BgRemovalMode.AUTO_CORNERS]: flood-fill from image border edges matching border color cluster
     * - [BgRemovalMode.FLOOD_FROM_TAP]: contiguous flood-fill from `(seedXNorm, seedYNorm)`
     * - [BgRemovalMode.COLOR_KEY]: global color removal matching `seedColorArgb`
     */
    fun removeBackground(
        src: Bitmap,
        mode: BgRemovalMode,
        toleranceFraction: Float = 0.22f,
        featherFraction: Float = 0.22f,
        seedColorArgb: Int? = null,
        seedXNorm: Float = 0f,
        seedYNorm: Float = 0f,
    ): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val maxDist = sqrt(3.0 * 255.0 * 255.0).toFloat()
        val tol = (toleranceFraction.coerceIn(0.03f, 0.85f)) * maxDist
        val softBand = (tol * featherFraction.coerceIn(0f, 0.65f)).coerceAtLeast(1f)
        val hardInner = (tol - softBand).coerceAtLeast(0f)

        val targets = when (mode) {
            BgRemovalMode.AUTO_CORNERS -> {
                collectBorderSeedColors(pixels, w, h)
            }
            BgRemovalMode.FLOOD_FROM_TAP -> {
                val sx = (seedXNorm.coerceIn(0f, 1f) * (w - 1)).roundToInt()
                val sy = (seedYNorm.coerceIn(0f, 1f) * (h - 1)).roundToInt()
                intArrayOf(seedColorArgb ?: pixels[sy * w + sx])
            }
            BgRemovalMode.COLOR_KEY -> {
                intArrayOf(seedColorArgb ?: pixels[0])
            }
        }

        when (mode) {
            BgRemovalMode.COLOR_KEY -> {
                val t = targets.firstOrNull() ?: pixels[0]
                for (i in pixels.indices) {
                    val p = pixels[i]
                    val a = Color.alpha(p)
                    if (a == 0) continue
                    val dist = colorDistance(p, t)
                    if (dist <= hardInner) {
                        pixels[i] = p and 0x00FFFFFF
                    } else if (dist < tol) {
                        val keep = ((dist - hardInner) / softBand).coerceIn(0f, 1f)
                        val newA = (a * keep).roundToInt().coerceIn(0, 255)
                        pixels[i] = (newA shl 24) or (p and 0x00FFFFFF)
                    }
                }
            }
            BgRemovalMode.AUTO_CORNERS, BgRemovalMode.FLOOD_FROM_TAP -> {
                val visited = BooleanArray(w * h)
                val queue = IntArray(w * h)
                var head = 0
                var tail = 0

                fun tryEnqueue(x: Int, y: Int) {
                    val idx = y * w + x
                    if (visited[idx]) return
                    val p = pixels[idx]
                    val a = Color.alpha(p)
                    if (a == 0) {
                        visited[idx] = true
                        queue[tail++] = idx
                        return
                    }
                    val dist = minDistanceToTargets(p, targets)
                    if (dist <= tol) {
                        visited[idx] = true
                        if (dist <= hardInner) {
                            pixels[idx] = p and 0x00FFFFFF
                        } else {
                            val keep = ((dist - hardInner) / softBand).coerceIn(0f, 1f)
                            val newA = (a * keep).roundToInt().coerceIn(0, 255)
                            pixels[idx] = (newA shl 24) or (p and 0x00FFFFFF)
                        }
                        queue[tail++] = idx
                    }
                }

                if (mode == BgRemovalMode.AUTO_CORNERS) {
                    val step = max(1, min(w, h) / 48)
                    for (x in 0 until w step step) {
                        tryEnqueue(x, 0)
                        tryEnqueue(x, h - 1)
                    }
                    for (y in 0 until h step step) {
                        tryEnqueue(0, y)
                        tryEnqueue(w - 1, y)
                    }
                    // Ensure all 4 exact corners are seeded
                    tryEnqueue(0, 0)
                    tryEnqueue(w - 1, 0)
                    tryEnqueue(0, h - 1)
                    tryEnqueue(w - 1, h - 1)
                } else {
                    val sx = (seedXNorm.coerceIn(0f, 1f) * (w - 1)).roundToInt()
                    val sy = (seedYNorm.coerceIn(0f, 1f) * (h - 1)).roundToInt()
                    tryEnqueue(sx, sy)
                }

                while (head < tail) {
                    val idx = queue[head++]
                    val x = idx % w
                    val y = idx / w
                    if (x > 0) tryEnqueue(x - 1, y)
                    if (x + 1 < w) tryEnqueue(x + 1, y)
                    if (y > 0) tryEnqueue(x, y - 1)
                    if (y + 1 < h) tryEnqueue(x, y + 1)
                }
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun collectBorderSeedColors(pixels: IntArray, w: Int, h: Int): IntArray {
        val samples = ArrayList<Int>(36)
        val corners = listOf(
            0 to 0,
            (w - 1) to 0,
            0 to (h - 1),
            (w - 1) to (h - 1),
            (w / 2) to 0,
            (w / 2) to (h - 1),
            0 to (h / 2),
            (w - 1) to (h / 2),
            (w / 4) to 0,
            (w * 3 / 4) to 0,
            (w / 4) to (h - 1),
            (w * 3 / 4) to (h - 1),
        )
        for ((x, y) in corners) {
            val c = pixels[y.coerceIn(0, h - 1) * w + x.coerceIn(0, w - 1)]
            if (Color.alpha(c) > 20) samples.add(c)
        }
        if (samples.isEmpty()) return intArrayOf(Color.WHITE)

        // Cluster very similar samples so we keep up to 4 representative border tones
        val clusters = ArrayList<Int>(4)
        for (s in samples) {
            if (clusters.none { colorDistance(it, s) < 38f }) {
                clusters.add(s)
                if (clusters.size >= 4) break
            }
        }
        return clusters.toIntArray()
    }

    private fun minDistanceToTargets(pixel: Int, targets: IntArray): Float {
        var best = Float.MAX_VALUE
        for (t in targets) {
            val d = colorDistance(pixel, t)
            if (d < best) best = d
        }
        return best
    }

    fun colorDistance(a: Int, b: Int): Float {
        val dr = (Color.red(a) - Color.red(b)).toFloat()
        val dg = (Color.green(a) - Color.green(b)).toFloat()
        val db = (Color.blue(a) - Color.blue(b)).toFloat()
        return sqrt(dr * dr + dg * dg + db * db)
    }

    fun trimTransparentBounds(src: Bitmap, paddingPx: Int = 4): Bitmap {
        val w = src.width
        val h = src.height
        val row = IntArray(w)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            src.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                if (Color.alpha(row[x]) > 8) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return src
        val l = (minX - paddingPx).coerceAtLeast(0)
        val t = (minY - paddingPx).coerceAtLeast(0)
        val r = (maxX + paddingPx + 1).coerceAtMost(w)
        val b = (maxY + paddingPx + 1).coerceAtMost(h)
        return Bitmap.createBitmap(src, l, t, (r - l).coerceAtLeast(1), (b - t).coerceAtLeast(1))
    }
}
